package com.mmjang.ankihelper.data.database;
import android.database.sqlite.SQLiteDatabase;

import com.mmjang.ankihelper.MyApplication;
import com.mmjang.ankihelper.data.history.History;
import com.mmjang.ankihelper.data.history.HistoryPOJO;
import com.mmjang.ankihelper.data.plan.OutputPlan;
import com.mmjang.ankihelper.data.plan.OutputPlanPOJO;
import com.mmjang.ankihelper.util.Trace;

import org.litepal.crud.DataSupport;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class MigrationUtil {
    public static boolean needMigration(){
        try {
            // 内部 ankihelper.db（LitePal 管理的内部库）若已被历史版本升级到较高 user_version，
            // LitePal 再打开时若低于 litepal.xml 版本会触发降级异常（Can't downgrade database）。
            // 这里检查内部库 user_version：>=4 说明该库已存在且旧 LitePal 数据已迁移到外部库，
            // 直接判定无需迁移，避免触发 LitePal 打开内部库造成降级崩溃。
            File dbFile = MyApplication.getContext().getDatabasePath("ankihelper.db");
            if (dbFile.exists()) {
                SQLiteDatabase db = SQLiteDatabase.openDatabase(dbFile.getPath(), null,
                        SQLiteDatabase.OPEN_READONLY);
                try {
                    if (db.getVersion() >= 4) {
                        return false;
                    }
                } finally {
                    db.close();
                }
            }
            List<OutputPlan> oldPlan = DataSupport.findAll(OutputPlan.class);
            List<History> oldHistory = DataSupport.findAll(History.class);
            if(oldPlan.size() == 0 && oldHistory.size() == 0){
                return false;
            }else{
                return true;
            }
        } catch (Exception e) {
            // 数据库被 ExternalDatabaseHelper 升到更高版本时，LitePal 打开会触发降级异常，
            // 此时说明旧 LitePal 数据已处理过，视为无需迁移，避免崩溃。
            Trace.e("MigrationUtil", "needMigration skip: " + e.getMessage(), e);
            return false;
        }
    }

    public static void migrate(){
        List<OutputPlan> oldPlan = DataSupport.findAll(OutputPlan.class);
        if(oldPlan.size() > 0) {
            List<OutputPlanPOJO> newPlan = new ArrayList<>();
            for (OutputPlan outputPlan : oldPlan) {
                OutputPlanPOJO np = new OutputPlanPOJO();
                np.setFieldsMap(outputPlan.getFieldsMap());
                np.setOutputModelId(outputPlan.getOutputModelId());
                np.setOutputDeckId(outputPlan.getOutputDeckId());
                np.setDictionaryKey(outputPlan.getDictionaryKey());
                np.setPlanName(outputPlan.getPlanName());
                newPlan.add(np);
            }
            ExternalDatabase.getInstance().refreshPlanWith(newPlan);
            DataSupport.deleteAll(OutputPlan.class);
        }
        List<History> oldHistory = DataSupport.findAll(History.class);
        List<HistoryPOJO> newHistory = new ArrayList<>();
        for(History history : oldHistory){
            HistoryPOJO hpojo = new HistoryPOJO();
            hpojo.setWord(history.getWord());
            hpojo.setType(history.getType());
            hpojo.setSentence(history.getSentence());
            hpojo.setNote(history.getNote());
            hpojo.setDictionary(history.getDictionary());
            hpojo.setDefinition(history.getDefinition());
            hpojo.setTimeStamp(history.getTimeStamp());
            newHistory.add(hpojo);
        }
        ExternalDatabase.getInstance().insertManyHistory(newHistory);
        DataSupport.deleteAll(History.class);
    }
}
