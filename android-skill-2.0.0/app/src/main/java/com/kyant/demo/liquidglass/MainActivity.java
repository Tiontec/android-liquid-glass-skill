package com.kyant.demo.liquidglass;

import android.app.Activity;
import android.os.Bundle;
import android.view.ViewGroup;

/** 液态玻璃演示 v2.0.0 —— 全玻璃 UI（面板/滑杆/开关/按钮均为玻璃 shader 渲染，见 GlassDemoView）。 */
public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        GlassDemoView view = new GlassDemoView(this);
        setContentView(view, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }
}
