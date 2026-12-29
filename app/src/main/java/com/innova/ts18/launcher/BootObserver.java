package com.innova.ts18.launcher;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
// Observe full boot only. Do not launch activities from the background.
public class BootObserver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())){
            context.getSharedPreferences("innova_layout",Context.MODE_PRIVATE).edit()
                .putLong("lastBootBroadcast",System.currentTimeMillis()).apply();
        }
    }
}
