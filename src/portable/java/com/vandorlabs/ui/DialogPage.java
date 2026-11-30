package com.vandorlabs.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A resolved page in GUI pixels. Bind an action by ID; the adapter never computes its rectangle. */
public final class DialogPage {
    private final List<DialogControl> controls;
    private final Map<Integer,DialogControl> byId;

    private DialogPage(Builder builder) {
        byId = Collections.unmodifiableMap(new LinkedHashMap<>(builder.controls));
        controls = Collections.unmodifiableList(new ArrayList<>(byId.values()));
    }

    public List<DialogControl> controls() { return controls; }
    public DialogControl control(int id) {
        DialogControl control = byId.get(id);
        if (control == null) throw new IllegalArgumentException("Missing dialog control " + id);
        return control;
    }

    public static final class Builder {
        private final Map<Integer, DialogControl> controls = new LinkedHashMap<>();

        public Builder add(int id, DialogControl.Kind kind, int x, int y, int w, int h, String label, boolean enabled) {
            return add(new DialogControl(id,kind,x,y,w,h,label,enabled));
        }
        public Builder add(DialogControl control) {
            if (controls.putIfAbsent(control.id,control) != null)
                throw new IllegalArgumentException("Duplicate dialog control " + control.id);
            return this;
        }
        public DialogPage build() { return new DialogPage(this); }
    }
}
