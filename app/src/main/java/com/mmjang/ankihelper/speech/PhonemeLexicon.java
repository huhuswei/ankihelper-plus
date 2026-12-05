package com.mmjang.ankihelper.speech;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 内置高频英文词音标表（英式 IPA），作为本地词典查询失败时的兜底。
 */
public final class PhonemeLexicon {

    private static final Map<String, String> DICT = new HashMap<>();

    static {
        put("a", "ə");
        put("an", "ən");
        put("the", "ðə");
        put("be", "biː");
        put("to", "tə");
        put("of", "ɒv");
        put("and", "ænd");
        put("in", "ɪn");
        put("that", "ðæt");
        put("have", "hæv");
        put("i", "aɪ");
        put("it", "ɪt");
        put("for", "fɔː");
        put("not", "nɒt");
        put("on", "ɒn");
        put("with", "wɪð");
        put("he", "hiː");
        put("as", "æz");
        put("you", "juː");
        put("do", "duː");
        put("at", "æt");
        put("this", "ðɪs");
        put("but", "bʌt");
        put("his", "hɪz");
        put("by", "baɪ");
        put("from", "frɒm");
        put("they", "ðeɪ");
        put("we", "wiː");
        put("say", "seɪ");
        put("her", "hɜː");
        put("she", "ʃiː");
        put("or", "ɔː");
        put("will", "wɪl");
        put("my", "maɪ");
        put("one", "wʌn");
        put("all", "ɔːl");
        put("would", "wʊd");
        put("there", "ðeə");
        put("their", "ðeə");
        put("what", "wɒt");
        put("so", "səʊ");
        put("up", "ʌp");
        put("out", "aʊt");
        put("if", "ɪf");
        put("about", "əˈbaʊt");
        put("who", "huː");
        put("get", "ɡet");
        put("which", "wɪtʃ");
        put("go", "ɡəʊ");
        put("me", "miː");
        put("when", "wen");
        put("make", "meɪk");
        put("can", "kæn");
        put("like", "laɪk");
        put("time", "taɪm");
        put("no", "nəʊ");
        put("just", "dʒʌst");
        put("him", "hɪm");
        put("know", "nəʊ");
        put("take", "teɪk");
        put("people", "ˈpiːpl");
        put("into", "ˈɪntə");
        put("year", "jɪə");
        put("your", "jɔː");
        put("good", "ɡʊd");
        put("some", "sʌm");
        put("could", "kʊd");
        put("them", "ðem");
        put("see", "siː");
        put("other", "ˈʌðə");
        put("than", "ðæn");
        put("then", "ðen");
        put("now", "naʊ");
        put("look", "lʊk");
        put("only", "ˈəʊnli");
        put("come", "kʌm");
        put("its", "ɪts");
        put("over", "ˈəʊvə");
        put("think", "θɪŋk");
        put("also", "ˈɔːlsəʊ");
        put("back", "bæk");
        put("after", "ˈɑːftə");
        put("use", "juːz");
        put("two", "tuː");
        put("how", "haʊ");
        put("our", "aʊə");
        put("work", "wɜːk");
        put("first", "fɜːst");
        put("well", "wel");
        put("way", "weɪ");
        put("even", "ˈiːvn");
        put("new", "njuː");
        put("want", "wɒnt");
        put("because", "bɪˈkɒz");
        put("any", "ˈeni");
        put("these", "ðiːz");
        put("give", "ɡɪv");
        put("day", "deɪ");
        put("most", "məʊst");
        put("us", "ʌs");
        put("very", "ˈveri");
    }

    private PhonemeLexicon() {
    }

    /** 查询单词 IPA 音标（不带斜杠定界符），未命中返回 null。 */
    public static String getIPA(String word) {
        if (word == null) {
            return null;
        }
        return DICT.get(word.trim().toLowerCase(Locale.US));
    }

    private static void put(String word, String ipa) {
        DICT.put(word, ipa);
    }
}
