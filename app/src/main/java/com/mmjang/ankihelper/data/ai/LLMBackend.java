package com.mmjang.ankihelper.data.ai;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class LLMBackend {

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final int CHAT_TIMEOUT_SECONDS = 60;
    private static final int STREAM_TIMEOUT_SECONDS = 120;
    private static final int MODEL_LIST_TIMEOUT_SECONDS = 10;
    /** 流式请求从发出到收到首个数据块(SSE data 行)的超时时间。
     *  超过该时间说明服务端迟迟无响应，直接报错，避免界面永久卡在"查询中…"。 */
    private static final int FIRST_TOKEN_TIMEOUT_SECONDS = 30;
    private static final long FIRST_TOKEN_TIMEOUT_MS = FIRST_TOKEN_TIMEOUT_SECONDS * 1000L;

    private final OkHttpClient chatClient;
    private final OkHttpClient streamClient;
    private final OkHttpClient modelListClient;
    private final String baseUrl;
    private final String apiKey;

    public LLMBackend(String baseUrl, String apiKey) {
        this.baseUrl = normalizeBaseUrl(baseUrl);
        this.apiKey = apiKey != null ? apiKey : "";

        this.chatClient = new OkHttpClient.Builder()
                .connectTimeout(CHAT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(CHAT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(CHAT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build();

        this.streamClient = new OkHttpClient.Builder()
                .connectTimeout(CHAT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(STREAM_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(CHAT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build();

        this.modelListClient = new OkHttpClient.Builder()
                .connectTimeout(MODEL_LIST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(MODEL_LIST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build();
    }

    private String normalizeBaseUrl(String url) {
        if (url == null || url.isEmpty()) {
            return "https://api.deepseek.com/";
        }
        if (!url.endsWith("/")) {
            url = url + "/";
        }
        return url;
    }

    public static class ChatMessage {
        private final String role;
        private final String content;

        public ChatMessage(String role, String content) {
            this.role = role;
            this.content = content;
        }

        public String getRole() { return role; }
        public String getContent() { return content; }
    }

    // ==================== Streaming ====================

    public interface StreamCallback {
        void onChunk(String delta);
        void onComplete(String fullContent);
        void onError(IOException error);

        /** Called when the model enters/exits a thinking/reasoning phase.
         *  active=true  -> first reasoning_content seen (model is thinking)
         *  active=false -> first content seen after reasoning (output begins) */
        default void onThinking(boolean active) {}
    }

    /** 正在执行的流式请求：线程 → OkHttp Call。
     *  只调用 Thread.interrupt() 无法唤醒阻塞在 socket 读上的线程，
     *  必须 cancel() 底层连接才能真正结束一次卡住的流式请求。 */
    private static final Map<Thread, Call> ACTIVE_STREAM_CALLS = new ConcurrentHashMap<>();

    /**
     * 取消一次流式请求（线程安全，可在任意线程调用）。
     * 被取消的请求不会触发 onComplete/onError，由调用方自行收尾界面状态。
     */
    public static void cancelStream(Thread streamThread) {
        if (streamThread == null) {
            return;
        }
        Call call = ACTIVE_STREAM_CALLS.remove(streamThread);
        if (call != null) {
            try {
                call.cancel();
            } catch (Exception ignored) {
                // ignore
            }
        }
        // 兜底：连接尚未登记时也要让读取循环尽快退出
        streamThread.interrupt();
    }

    /**
     * OpenAI-compatible chat completion (streaming via SSE).
     * Runs on a background thread; callbacks fire on that thread.
     *
     * 约定：一次流式请求必定以 onComplete 或 onError 结束（调用方主动 cancelStream 除外），
     * 否则上层界面会永久停留在"查询中…"。
     *
     * @param threadOut optional single-element array to receive the background thread
     *                  reference, allowing the caller to cancel it via {@link #cancelStream(Thread)}.
     */
    public void chatCompletionStream(List<ChatMessage> messages, String model,
                                      float temperature, StreamCallback callback,
                                      Thread[] threadOut) {
        Thread t = new Thread(() -> runStream(messages, model, temperature, callback));
        t.setDaemon(true);
        if (threadOut != null && threadOut.length > 0) {
            threadOut[0] = t;
        }
        t.start();
    }

    private void runStream(List<ChatMessage> messages, String model, float temperature,
                           StreamCallback callback) {
        final Thread currentThread = Thread.currentThread();
        final AtomicBoolean firstDataArrived = new AtomicBoolean(false);
        final AtomicBoolean firstDataTimeout = new AtomicBoolean(false);
        final Timer firstTokenTimer = new Timer("AI-FirstToken-Timeout", true);
        try {
            JSONObject body;
            try {
                body = new JSONObject();
                body.put("model", model);
                body.put("temperature", temperature);
                body.put("stream", true);

                JSONArray messagesArr = new JSONArray();
                for (ChatMessage msg : messages) {
                    JSONObject msgObj = new JSONObject();
                    msgObj.put("role", msg.getRole());
                    msgObj.put("content", msg.getContent());
                    messagesArr.put(msgObj);
                }
                body.put("messages", messagesArr);
            } catch (Exception e) {
                callback.onError(new IOException("Failed to build request body", e));
                return;
            }

            Request request = buildPostRequest("v1/chat/completions", body.toString());
            Call call = streamClient.newCall(request);
            ACTIVE_STREAM_CALLS.put(currentThread, call);

            try (Response response = call.execute()) {
                if (!response.isSuccessful()) {
                    String errorBody = response.body() != null ? response.body().string() : "";
                    callback.onError(new IOException("API error " + response.code() + ": " + errorBody));
                    return;
                }

                // 首 token 看门狗：超时后 cancel 底层连接（仅 interrupt 唤不醒 socket 读），
                // 让阻塞中的 readLine 抛 IOException，从而必定走到 onError。
                firstTokenTimer.schedule(new TimerTask() {
                    @Override
                    public void run() {
                        if (firstDataArrived.get()) {
                            return;
                        }
                        Call activeCall = ACTIVE_STREAM_CALLS.get(currentThread);
                        if (activeCall == null) {
                            return;
                        }
                        firstDataTimeout.set(true);
                        activeCall.cancel();
                    }
                }, FIRST_TOKEN_TIMEOUT_MS);

                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(response.body().byteStream(), "UTF-8"));
                StringBuilder fullContent = new StringBuilder();
                String line;
                boolean isThinking = false;

                while (!currentThread.isInterrupted()) {
                    line = reader.readLine();
                    if (line == null) {
                        // 服务端正常关闭连接
                        break;
                    }
                    if (!line.startsWith("data: ")) {
                        continue;
                    }
                    String data = line.substring(6).trim();
                    if ("[DONE]".equals(data)) {
                        // 显式结束标记：立即收尾，不再等待服务端断开连接
                        // （部分服务端发完 [DONE] 后仍保持长连接，会让界面一直停在流式中）
                        break;
                    }
                    if (!firstDataArrived.get()) {
                        firstDataArrived.set(true);
                        firstTokenTimer.cancel();
                    }

                    try {
                        JSONObject json = new JSONObject(data);
                        JSONArray choices = json.getJSONArray("choices");
                        if (choices.length() > 0) {
                            JSONObject delta = choices.getJSONObject(0).optJSONObject("delta");
                            if (delta != null) {
                                // Detect thinking/reasoning content (e.g. DeepSeek-R1)
                                if (!delta.isNull("reasoning_content")) {
                                    String rc = delta.optString("reasoning_content", "");
                                    if (!rc.isEmpty() && !isThinking) {
                                        isThinking = true;
                                        callback.onThinking(true);
                                    }
                                }
                                // Normal content chunk
                                if (!delta.isNull("content")) {
                                    String content = delta.optString("content", "");
                                    if (!content.isEmpty()) {
                                        if (isThinking) {
                                            isThinking = false;
                                            callback.onThinking(false);
                                        }
                                        fullContent.append(content);
                                        callback.onChunk(content);
                                    }
                                }
                            }
                        }
                    } catch (Exception ignored) {
                        // Skip malformed JSON in SSE stream
                    }
                }

                if (firstDataTimeout.get() && !firstDataArrived.get()) {
                    // 首 token 超时：向调用方报告具体原因，让 UI 能解锁并提示用户
                    callback.onError(new IOException(
                            "等待 AI 首个响应超时（" + FIRST_TOKEN_TIMEOUT_SECONDS + "s）"));
                    return;
                }
                if (currentThread.isInterrupted()) {
                    // 调用方主动取消（切换查询/关闭界面）：不再回调，由调用方自行收尾
                    return;
                }
                callback.onComplete(fullContent.toString());
            }
        } catch (IOException e) {
            if (firstDataTimeout.get() && !firstDataArrived.get()) {
                callback.onError(new IOException(
                        "等待 AI 首个响应超时（" + FIRST_TOKEN_TIMEOUT_SECONDS + "s）", e));
            } else if (!currentThread.isInterrupted()) {
                // Do not report errors caused by intentional interruption
                callback.onError(e);
            }
        } catch (Exception e) {
            // 兜底：任何非 IO 异常也要通知调用方，避免界面永远停在"查询中…"
            if (!currentThread.isInterrupted()) {
                callback.onError(new IOException("AI 流式请求异常: " + e.getMessage(), e));
            }
        } finally {
            firstTokenTimer.cancel();
            ACTIVE_STREAM_CALLS.remove(currentThread);
        }
    }

    // ==================== Non-Streaming ====================

    /**
     * OpenAI-compatible chat completion (non-streaming).
     *
     * @param messages    list of chat messages
     * @param model       model name (e.g. "DeepSeek-V3", "gpt-4o-mini")
     * @param temperature temperature (0.0 ~ 2.0)
     * @return the content string from choices[0].message.content
     * @throws IOException on network errors or non-2xx responses
     */
    public String chatCompletion(List<ChatMessage> messages, String model, float temperature) throws IOException {
        JSONObject body = new JSONObject();
        try {
            body.put("model", model);
            body.put("temperature", temperature);
            body.put("stream", false);

            JSONArray messagesArr = new JSONArray();
            for (ChatMessage msg : messages) {
                JSONObject msgObj = new JSONObject();
                msgObj.put("role", msg.getRole());
                msgObj.put("content", msg.getContent());
                messagesArr.put(msgObj);
            }
            body.put("messages", messagesArr);
        } catch (Exception e) {
            throw new IOException("Failed to build request body", e);
        }

        Request request = buildPostRequest("v1/chat/completions", body.toString());

        try (Response response = chatClient.newCall(request).execute()) {
            String responseBody = response.body() != null ? response.body().string() : "";
            if (!response.isSuccessful()) {
                throw new IOException("API error " + response.code() + ": " + responseBody);
            }
            return extractContentFromResponse(responseBody);
        }
    }

    /**
     * Fetch available models from /v1/models endpoint.
     *
     * @return list of model IDs
     * @throws IOException on network errors
     */
    public List<String> fetchModels() throws IOException {
        Request request = new Request.Builder()
                .url(baseUrl + "v1/models")
                .get()
                .header("Authorization", "Bearer " + apiKey)
                .build();

        try (Response response = modelListClient.newCall(request).execute()) {
            String responseBody = response.body() != null ? response.body().string() : "";
            if (!response.isSuccessful()) {
                throw new IOException("Failed to fetch models: " + response.code() + " " + responseBody);
            }

            List<String> models = new ArrayList<>();
            JSONObject json = new JSONObject(responseBody);
            JSONArray data = json.getJSONArray("data");
            for (int i = 0; i < data.length(); i++) {
                JSONObject modelObj = data.getJSONObject(i);
                models.add(modelObj.getString("id"));
            }
            return models;
        } catch (Exception e) {
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException("Failed to parse model list", e);
        }
    }

    private Request buildPostRequest(String path, String jsonBody) {
        RequestBody requestBody = RequestBody.create(jsonBody, JSON);
        return new Request.Builder()
                .url(baseUrl + path)
                .post(requestBody)
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .build();
    }

    private String extractContentFromResponse(String responseBody) throws IOException {
        try {
            JSONObject json = new JSONObject(responseBody);
            JSONArray choices = json.getJSONArray("choices");
            if (choices.length() == 0) {
                throw new IOException("API returned empty choices");
            }
            JSONObject message = choices.getJSONObject(0).getJSONObject("message");
            return message.isNull("content") ? "" : message.optString("content", "");
        } catch (Exception e) {
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException("Failed to parse response: " + responseBody, e);
        }
    }
}
