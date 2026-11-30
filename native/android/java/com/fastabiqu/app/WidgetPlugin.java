package com.fastabiqu.app;

import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "Widget")
public class WidgetPlugin extends Plugin {
    @PluginMethod
    public void update(PluginCall call) {
        String data = call.getString("data", "{}");
        WidgetUtil.save(getContext(), data);
        WidgetUtil.refreshAll(getContext());
        call.resolve();
    }

    /** Saves what the background check needs (same account), then schedules it. */
    @PluginMethod
    public void setPush(PluginCall call) {
        android.content.SharedPreferences.Editor e = getContext().getSharedPreferences(NudgeWorker.PREFS, android.content.Context.MODE_PRIVATE).edit();
        e.putString("uid", call.getString("uid", "")).putString("key", call.getString("key", "")).putString("db", call.getString("db", ""));
        String rt = call.getString("rt", ""); if (!rt.isEmpty()) e.putString("rt", rt);
        com.getcapacitor.JSArray seen = call.getArray("seen");
        if (seen != null) {
            java.util.Set<String> s = new java.util.HashSet<>(getContext().getSharedPreferences(NudgeWorker.PREFS, android.content.Context.MODE_PRIVATE).getStringSet("seen", new java.util.HashSet<String>()));
            try { for (int i = 0; i < seen.length(); i++) s.add(seen.getString(i)); } catch (Exception ignored) { }
            e.putStringSet("seen", s);
        }
        e.apply();
        NudgeWorker.schedule(getContext());
        call.resolve();
    }
}
