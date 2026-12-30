package com.glasscanvas.audit;
public class Main extends android.app.Activity {
  @Override public void onCreate(android.os.Bundle b) {
    super.onCreate(b);
    android.util.Log.i("AUDIT", "helper-opened extra=" + getIntent().getStringExtra("from"));
    if (getIntent().getBooleanExtra("crash", false)) throw new RuntimeException("deliberate audit crash");
    android.widget.TextView t = new android.widget.TextView(this);
    t.setText("Audit Helper Screen"); t.setTextSize(28); t.setPadding(60, 300, 60, 60); setContentView(t);
  }
}
