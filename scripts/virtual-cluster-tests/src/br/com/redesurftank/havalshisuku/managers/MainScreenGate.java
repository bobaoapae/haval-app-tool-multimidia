package br.com.redesurftank.havalshisuku.managers;

import java.util.ArrayList;
import java.util.List;

/** Records the engine-state events handed over; the Android Auto and CarPlay maps are not faked. */
public final class MainScreenGate {
    public static final List<Object> engineStates = new ArrayList<>();
    public static void onEngineState(Object value) { engineStates.add(value); }
}
