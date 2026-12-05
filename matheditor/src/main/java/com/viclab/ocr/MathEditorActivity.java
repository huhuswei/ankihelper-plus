package com.viclab.ocr;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Xfermode;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.viclab.ocr.mathpix.MathpixOCR;
import com.viclab.ocr.mathpix.MathxView;
import com.viclab.ocr.share.SharePopupWindow;
import com.viclab.ocr.ui.widget.NoteEditText;
import com.viclab.ocr.util.ImageUtils;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import me.rosuh.filepicker.config.FilePickerManager;
import me.rosuh.filepicker.filetype.RasterImageFileType;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Response;


public class MathEditorActivity extends AppCompatActivity implements View.OnTouchListener {

	private static final String TAG = "VIC OCR";

	private LinearLayout loader;
	private LinearLayout canvasHolder;
	private LinearLayout contentView;
//	private LinearLayout loadView;
//	private EditText codeEditor;
	private TextView statusView;
	private Button buttonClear;
	private Button buttonModeDraw;
	private Button buttonModeErase;
	private Button buttonLoad;
	private Button buttonOCR;
	private Button buttonReset;
	private Button buttonCopy;
	private Button buttonSubmit;
	private Button buttonShare;
	private MathxView mathPreview;
	private NoteEditText mathView;

	private CanvasView canvasView;
	private Paint mPaint;
	private int mColor;
	private final int STROKE_PAINT = 10;
	private final int STROKE_ERASE = 120;

	private HttpConnection httpConnection = HttpConnection.getInstance();
	private String currentLatex = null;

	@Override
	protected void onCreate(@Nullable Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.main);

		initializeViews();
		initializeCanvas();
		handleIntent();
	}

	@Override
	protected void onNewIntent(Intent intent) {
		super.onNewIntent(intent);
		setIntent(intent);
		handleIntent();
	}

	private void initializeViews() {
		loader = findViewById(R.id.loader);
		canvasHolder = findViewById(R.id.canvas_holder);
		contentView = findViewById(R.id.latex_holder);
//		loadView = findViewById(R.id.latex_loader);
//		codeEditor = findViewById(R.id.codeEditor);
		statusView = findViewById(R.id.statusView);
		buttonClear = findViewById(R.id.button_clear);
		buttonModeDraw = findViewById(R.id.button_mode_draw);
		buttonModeErase = findViewById(R.id.button_mode_erase);
		buttonLoad = findViewById(R.id.button_load);
		buttonOCR = findViewById(R.id.button_ocr);
		buttonReset = findViewById(R.id.button_reset);
		buttonCopy = findViewById(R.id.button_copy);
		buttonSubmit = findViewById(R.id.button_submit);
		buttonShare = findViewById(R.id.button_share);
		mathPreview = findViewById(R.id.mathPreview);
		mathView = findViewById(R.id.mathView);

		mathView.setOnTouchListener(this);

		mathPreview.setInitialScale(200);
		mathPreview.setVerticalScrollBarEnabled(false);
		mathPreview.setHorizontalScrollBarEnabled(false);
		mathPreview.getSettings().setDisplayZoomControls(true);
		mathPreview.getSettings().setBuiltInZoomControls(false);
		mathPreview.getSettings().setSupportZoom(true);

		buttonClear.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				canvasView.clearCanvas();
			}
		});

		buttonLoad.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View view) {
				canvasView.clearCanvas();
				selectFile();
			}
		});
		buttonOCR.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				processOCR();
			}
		});

		buttonModeDraw.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View view) {
				canvasView.setModeDraw();
				buttonModeDraw.setEnabled(false);
				buttonModeErase.setEnabled(true);
			}
		});

		buttonModeErase.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View view) {
				canvasView.setModeErase();
				buttonModeErase.setEnabled(false);
				buttonModeDraw.setEnabled(true);
			}
		});

		buttonReset.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
//				codeEditor.setText(null);
				canvasView.clearCanvas();
				statusView.setText(null);
				statusView.setBackgroundColor(ContextCompat.getColor(MathEditorActivity.this, R.color.colorWhite));
				mathView.setText("");
				mathPreview.setText("");
				statusView.setText(null);
				statusView.setBackgroundColor(ContextCompat.getColor(MathEditorActivity.this, R.color.colorWhite));
				currentLatex = null;
			}
		});

		buttonCopy.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View view) {
				if (currentLatex == null) {
					statusView.setText(R.string.message_latex_empty);
					return;
				}
				ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
				ClipData clip = ClipData.newPlainText(getString(R.string.app_name), currentLatex);
				if (clipboard != null) clipboard.setPrimaryClip(clip);
				Toast.makeText(MathEditorActivity.this, getString(R.string.message_copy), Toast.LENGTH_SHORT).show();
			}
		});

		buttonSubmit.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				submitLatex();
			}
		});

		buttonShare.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View view) {
				String text = mathView.getText().toString();
				if(text != null && !text.equals("")) {
					LinearLayout mLayoutRoot;
					mLayoutRoot = new LinearLayout(view.getContext());
					//实例化分享窗口
					SharePopupWindow spw = new SharePopupWindow(MathEditorActivity.this, text);
					;
					// 显示窗口
					spw.showAtLocation(mLayoutRoot, Gravity.BOTTOM, 0, 0);
				}
			}
		});

		mathView.addTextChangedListener(new TextWatcher() {
			@Override
			public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {

			}

			@Override
			public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {

			}

			@Override
			public void afterTextChanged(Editable editable) {
//				mathPreview.setText("$${\\Huge " + mathView.getText().toString() + "}$$");
//				String latex = stripInline(mathView.getText().toString());
				String latex = mathView.getText().toString();

				if(!latex.equals("")) {
					contentView.setVisibility(View.VISIBLE);
					String change = convertInline(latex);
					if(!latex.equals(change)) {
						mathView.setText(change);
						latex = change;
					}
//					latex = String.format("$$%s$$", latex);
					mathPreview.setText(latex);
				} else
					contentView.setVisibility(View.GONE);
			}
		});
	}

	private void initializeCanvas() {
		canvasView = new CanvasView(this);
		canvasHolder.addView(canvasView);
		mColor = Color.BLACK;
		mPaint = new Paint();
		mPaint.setAntiAlias(true);
		mPaint.setDither(true);
		mPaint.setColor(mColor);
		mPaint.setStyle(Paint.Style.STROKE);
		mPaint.setStrokeJoin(Paint.Join.ROUND);
		mPaint.setStrokeCap(Paint.Cap.ROUND);
		mPaint.setStrokeWidth(STROKE_PAINT);
	}


	private void processOCR() {
		loader.setVisibility(View.VISIBLE);
		statusView.setText(null);
		statusView.setBackgroundColor(ContextCompat.getColor(MathEditorActivity.this, R.color.colorWhite));
		mathView.setText("");
		mathPreview.setText("");
		currentLatex = null;
		Bitmap bitmap = Bitmap.createBitmap(canvasView.getWidth(), canvasView.getHeight(), Bitmap.Config.ARGB_8888);
		bitmap.eraseColor(Color.WHITE);
		Canvas canvas = new Canvas(bitmap);
		canvasView.draw(canvas);
		callServiceAPI(bitmap);
	}

	@SuppressLint("SetTextI18n")
	private void callServiceAPI(final Bitmap bitmap) {
		try {
			MathpixOCR.UploadParams mathpixParams = new MathpixOCR.UploadParams(bitmap);
			MathpixOCR mathpixOCR = new MathpixOCR(new MathpixOCR.ResultListener() {
				@Override
				public void onError(String message) {
					recognizeFinished(false, message);
				}

				@Override
				public void onSuccess(String latex) {
					recognizeFinished(true, latex.trim());
				}
			});
			mathpixOCR.execute(mathpixParams);
		} catch (Exception e) {
			e.printStackTrace();
			statusView.setText("OCR 错误：" + e.getMessage());
			loader.setVisibility(View.GONE);
		}
	}

	private void recognizeFinished(boolean success, String result) {
		loader.setVisibility(View.GONE);
		Log.w(TAG, "Recognize Result : " + (success ? "" : "FAIL : ") + result);
		mathView.setText(result);
		currentLatex = result;
		contentView.setVisibility(View.VISIBLE);
//		loadView.setVisibility(View.VISIBLE);
		mathPreview.setWebViewClient(new WebViewClient() {
			@Override
			public void onPageStarted(WebView view, String url, Bitmap favicon) {
				super.onPageStarted(view, url, favicon);
				Log.w(TAG, "MathView onPageStarted : " + url);
			}

			@Override
			public void onPageFinished(WebView view, String url) {
				super.onPageFinished(view, url);
				Log.w(TAG, "MathView onPageFinished : " + url);
				runOnUiThread(new Runnable() {
					@Override
					public void run() {
						Handler delayer = new Handler();
						delayer.postDelayed(new Runnable() {
							@Override
							public void run() {
//								loadView.setVisibility(View.GONE);
								contentView.setVisibility(View.VISIBLE);
							}
						}, 1000);
					}
				});
			}
		});
//		String latex = stripInline(result);
//		latex = String.format("$$%s$$", latex);
		mathPreview.setText(result);
	}

	private String stripInline(String text) {
		String[][] inlineArr = {
				{ "\\(", "\\)"},
				{"\\[", "\\]"}
		};
		String latex = text.trim();
		for(String[] inline : inlineArr) {
			String start = inline[0];
			String end = inline[1];
			if (latex.startsWith(start) && latex.endsWith(end)) {
				latex = latex.trim().substring(start.length(), latex.lastIndexOf(end)).trim();
				break;
			}
		}
		return latex;
	}

	private String convertInline(String text) {
		String regex = "(\\${1,2})(.+?)(\\${1,2})";
		String latex = text.replaceAll(regex, "\\\\($2\\\\)");
		return latex;
	}

	private void submitLatex() {
		loader.setVisibility(View.VISIBLE);
		if (currentLatex == null) {
			statusView.setText(R.string.message_latex_empty);
			return;
		}
//		if (codeEditor.getText() == null || codeEditor.getText().toString().trim().equals("")) {
//			statusView.setText(R.string.message_index_empty);
//			return;
//		}
//		new Thread() {
//			public void run() {
//				httpConnection.requestWebServer(codeEditor.getText().toString(), currentLatex, callback);
//			}
//		}.start();
	}

	private final Callback callback = new Callback() {
		@Override
		public void onFailure(Call call, IOException e) {
			runOnUiThread(new Runnable() {
				@Override
				public void run() {
					loader.setVisibility(View.GONE);
					Log.d(TAG, "callback 错误：" + e.getMessage());
					statusView.setText(getString(R.string.message_submit_error) + e.getMessage());
					statusView.setBackgroundColor(ContextCompat.getColor(MathEditorActivity.this, R.color.colorDanger));
				}
			});
		}
		@Override
		public void onResponse(Call call, Response response) throws IOException {
			runOnUiThread(new Runnable() {
				@Override
				public void run() {
					loader.setVisibility(View.GONE);
					String body = null;
					try {
						body = response.body().string().trim();
					} catch (Exception e) {
						e.printStackTrace();
					}
					Log.d(TAG, "服务响应Body:" + body);
					if (response.code() == 200) {
						statusView.setText(getString(R.string.message_submit_result) + body);
						statusView.setBackgroundColor(ContextCompat.getColor(MathEditorActivity.this, R.color.colorSuccess));
					} else {
						statusView.setText(getString(R.string.message_submit_error) + body);
						statusView.setBackgroundColor(ContextCompat.getColor(MathEditorActivity.this, R.color.colorWarning));
					}
				}
			});
		}
	};

	@Override
	public boolean onTouch(View view, MotionEvent motionEvent) {
		//触摸的是EditText并且当前EditText可以滚动则将事件交给EditText处理；否则将事件交由其父类处理
		if ((view.getId() == R.id.mathView && canVerticalScroll(mathView))) {
			view.getParent().requestDisallowInterceptTouchEvent(true);
			if (motionEvent.getAction() == MotionEvent.ACTION_UP) {
				view.getParent().requestDisallowInterceptTouchEvent(false);
			}
		}

		return false;
	}

	/**
	 * EditText竖直方向是否可以滚动
	 * @param editText  需要判断的EditText
	 * @return  true：可以滚动   false：不可以滚动
	 */
	private boolean canVerticalScroll(EditText editText) {
		//滚动的距离
		int scrollY = editText.getScrollY();
		//控件内容的总高度
		int scrollRange = editText.getLayout().getHeight();
		//控件实际显示的高度
		int scrollExtent = editText.getHeight() - editText.getCompoundPaddingTop() -editText.getCompoundPaddingBottom();
		//控件内容总高度与实际显示高度的差值
		int scrollDifference = scrollRange - scrollExtent;

		if(scrollDifference == 0) {
			return false;
		}

		return (scrollY > 0) || (scrollY < scrollDifference - 1);
	}

	public class CanvasView extends View {

		private Bitmap mBitmap;

		public Canvas getmCanvas() {
			return mCanvas;
		}

		private Canvas mCanvas;
		private Path mPath;
		private Paint mBitmapPaint;
		private Paint mErasePaint;
		private float lastEraseX = 0, lastEraseY = 0;
		private boolean eraseMode;
		private boolean drawMode;

		private float mX, mY;
		private static final float TOUCH_TOLERANCE = 4;

		public CanvasView(Context c) {
			super(c);
			mPath = new Path();
			mBitmapPaint = new Paint(Paint.DITHER_FLAG);
			mErasePaint = new Paint();
			mErasePaint.setColor(Color.GRAY);
			mErasePaint.setStrokeWidth(5);
			mErasePaint.setStyle(Paint.Style.STROKE);
		}

		@Override
		protected void onSizeChanged(int w, int h, int oldw, int oldh) {
			if(w !=0 && h != 0) {
				super.onSizeChanged(w, h, oldw, oldh);
				mBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
				mCanvas = new Canvas(mBitmap);
			}
		}

		@Override
		protected void onDraw(Canvas canvas) {
			canvas.drawColor(Color.TRANSPARENT);
			canvas.drawBitmap(mBitmap, 0, 0, mBitmapPaint);
			canvas.drawPath(mPath, mPaint);
		}

		public void setModeDraw() {
			eraseMode = false;
			drawMode = true;
			lastEraseX = 0;
			lastEraseY = 0;
			mPaint.setXfermode(null);
			mPaint.setStrokeWidth(STROKE_PAINT);
		}

		public void setModeErase() {
			drawMode = false;
			eraseMode = true;
			mPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
			mPaint.setStrokeWidth(STROKE_ERASE);
		}

		private void touch_start(float x, float y) {
			mPath.reset();
			mPath.moveTo(x, y);
			mX = x;
			mY = y;
			if (eraseMode) {
				mCanvas.drawCircle(x, y, STROKE_ERASE / 2, mErasePaint);
				lastEraseX = x;
				lastEraseY = y;
			}
		}

		private void touch_move(float x, float y) {
			if (eraseMode) {
				mErasePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
				mCanvas.drawCircle(lastEraseX, lastEraseY, STROKE_ERASE / 2, mErasePaint);
				mErasePaint.setXfermode(null);
				mCanvas.drawCircle(x, y, STROKE_ERASE / 2, mErasePaint);
				lastEraseX = x;
				lastEraseY = y;
				mPath.lineTo(x, y);
				mCanvas.drawPath(mPath, mPaint);
				mPath.reset();
				mPath.moveTo(x, y);
				mX = x;
				mY = y;
			} else {
				float dx = Math.abs(x - mX);
				float dy = Math.abs(y - mY);
				if (dx >= TOUCH_TOLERANCE || dy >= TOUCH_TOLERANCE) {
					mPath.quadTo(mX, mY, (x + mX)/2, (y + mY)/2);
					mX = x;
					mY = y;
				}
			}
		}

		private void touch_up(float x, float y) {
			if (eraseMode) {
				mErasePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
				mCanvas.drawCircle(lastEraseX, lastEraseY, STROKE_ERASE / 2, mErasePaint);
				mErasePaint.setXfermode(null);
				lastEraseX = x;
				lastEraseY = y;
			}
			mPath.lineTo(mX, mY);
			mCanvas.drawPath(mPath, mPaint);
			mPath.reset();
		}

		@SuppressLint("ClickableViewAccessibility")
		@Override
		public boolean onTouchEvent(MotionEvent event) {
			float x = event.getX();
			float y = event.getY();
			switch (event.getAction()) {
				case MotionEvent.ACTION_DOWN:
					touch_start(x, y);
					invalidate();
					break;
				case MotionEvent.ACTION_MOVE:
					touch_move(x, y);
					invalidate();
					break;
				case MotionEvent.ACTION_UP:
					touch_up(x, y);
					invalidate();
					break;
			}
			return true;
		}

		public void clearCanvas() {
			if (mCanvas == null) return;
			Paint clearPaint  = new Paint();
			Xfermode xMode = new PorterDuffXfermode(PorterDuff.Mode.CLEAR);
			clearPaint.setXfermode(xMode);
			int iCnt = mCanvas.save();
			mCanvas.drawBitmap(mBitmap, 0,0, clearPaint);
			mCanvas.restoreToCount(iCnt);
			invalidate();
		}

	}


	void selectFile() {
		FilePickerManager.INSTANCE
				.from(this)
				.maxSelectable(1)
				.showCheckBox(false)
				.registerFileType(Arrays.asList(new RasterImageFileType()), true)
				.forResult(FilePickerManager.REQUEST_CODE);
	}

	@Override
	protected void onActivityResult(int requestCode, int resultCode, Intent intent) {
		super.onActivityResult(requestCode, resultCode, intent);
		if (requestCode == FilePickerManager.REQUEST_CODE && resultCode == Activity.RESULT_OK) {
			List<String> paths = FilePickerManager.obtainData();
			if (paths.size() > 0) {
				if (paths.size() > 1) return;

				Thread thread = new Thread(new Runnable() {
					@Override
					public void run() {
						try {
							Bitmap bitmap = BitmapFactory.decodeFile(paths.get(0));
							canvasView.getmCanvas().drawBitmap(bitmap, 0, 0, new Paint());
//							BitmapDrawable bd = new BitmapDrawable(bitmap);
//							canvasView.setBackground(bd);
						} catch (Exception e) {
							e.printStackTrace();
						}
					}
				});
				thread.start();
			}
		}
	}

	private void handleIntent() {
		canvasView.clearCanvas();
		Intent intent = getIntent();
		String action = intent.getAction();
		String type = intent.getType();

		if (action.equals(Intent.ACTION_SEND) && type.startsWith("image/")) {
			Uri uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
			//接收多张图片
			// ArrayList<Uri> uris=intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
			if (uri != null) {
				Log.i("uri", uri.getEncodedPath());
				Bitmap bitmap = ImageUtils.ImageSizeCompress(this, uri);
				canvasView.getmCanvas().drawBitmap(bitmap, 0, 0, new Paint());
			}
		}
	}
}
