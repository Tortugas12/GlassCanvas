package com.glasscanvas.audit;
public class Tile extends android.service.quicksettings.TileService {
  @Override public void onClick() { android.util.Log.i("AUDIT", "tile-clicked"); }
}
