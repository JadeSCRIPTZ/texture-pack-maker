package com.jadescriptz.tpm.core;

import java.util.ArrayList;
import java.util.List;

/** Everything saved in profile.json. New fields get their default when an old file is loaded. */
public final class Profile {
    public String name = "My Texture Pack";
    public String description = "Made with Texture Pack Maker";
    public String targetVersion = "";
    public int packFormat;
    /** Folder for .zip exports; blank means the resourcepacks folder. */
    public String exportDir = "";
    public List<Integer> recentColors = new ArrayList<>();
    public int color = 0xFF3AB3DA;
    public int brushSize = 1;
    public float opacity = 1f;
    public boolean grid = true;
    public String lastTexture = "block/stone.png";
    public String category = "All";
}
