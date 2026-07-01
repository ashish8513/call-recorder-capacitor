package com.example.callrecorder;

import android.os.Bundle;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        // Register the custom native plugin before the bridge initializes.
        registerPlugin(CallRecorderPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
