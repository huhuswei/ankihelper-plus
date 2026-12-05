package com.viclab.ocr.mathpix;

import com.viclab.ocr.BuildConfig;

/**
 * Created by Admin on 2/1/2017.
 */
public class Constant {

    public Constant(){}
    // 默认密钥不再写死在源码中：构建时由 BuildConfig 注入（见 matheditor/build.gradle），
    // 未注入时为空字符串，用户可在设置中填写自己的 Mathpix 凭据。
    public static String app_id = BuildConfig.MATH_PIX_APP_ID;
    public static String app_key = BuildConfig.MATH_PIX_APP_KEY;
    public static String base_Url="https://api.mathpix.com/v3/text";

    public static String URL_SCHEME="xxx";
    public static String URL_HOST="xxx";
    public static String URL_PATH="xxx";
    public static String URL_QUERY_INDEX="xxx";
    public static String URL_QUERY_ANSWER="xxx";

}
