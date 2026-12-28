package br.com.redesurftank.havalshisuku.managers;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class CameraViewToolTest {
    private static final int FRONT = 1;
    private static final int FRONT_IND = 9;
    private static final int REAR_IND = 10;

    /** Time only moves in pause(). */
    private static class FakeUnit implements CameraViewTool.Unit360 {
        final List<String> writes = new ArrayList<>();
        int ind = REAR_IND;
        long now;
        long cancelAt = Long.MAX_VALUE;
        boolean canCancel = true;
        /** The write (1-based) the unit obeys; 0 = none. */
        int obeys = 1;

        @Override public void write(int id, int value) {
            writes.add((id == CameraViewTool.SEL ? "sel" : "soft") + value + "@" + now);
            if (writes.size() != obeys) return;
            ind = id == CameraViewTool.SEL ? value + 8 : value == 1 ? CameraViewTool.SIDES_INDICATION : REAR_IND;
        }
        @Override public int indication() { return ind; }
        @Override public void pause(long ms) { now += ms; }
        @Override public boolean cancelled() { return canCancel && now >= cancelAt; }
        @Override public boolean canCancel() { return canCancel; }
    }

    private final FakeUnit unit = new FakeUnit();

    private int front() throws Exception {
        return CameraViewTool.request(unit, true, FRONT, FRONT_IND);
    }

    @Test public void acceptedViewIsWrittenOnce() throws Exception {
        assertEquals(FRONT_IND, front());
        assertEquals(Collections.singletonList("sel1@0"), unit.writes);
    }

    @Test public void missedWriteIsRepeatedOnce() throws Exception {
        unit.obeys = 2;
        assertEquals(FRONT_IND, front());
        assertEquals(Arrays.asList("sel1@0", "sel1@1600"), unit.writes);
    }

    @Test public void reverseBeforeTheRepeatStopsIt() throws Exception {
        // PR #178 review: button in D, then R within the ~1.5 s before the repeat.
        unit.obeys = 2;
        unit.cancelAt = 900;
        assertEquals(REAR_IND, front());
        assertEquals(Collections.singletonList("sel1@0"), unit.writes);
    }

    @Test public void reverseBeforeTheFirstWriteStopsItToo() throws Exception {
        unit.cancelAt = 0;
        front();
        assertEquals(Collections.emptyList(), unit.writes);
    }

    @Test public void reverseWhileLeavingSideBySideStopsTheNewView() throws Exception {
        unit.ind = CameraViewTool.SIDES_INDICATION;
        unit.cancelAt = 200;
        front();
        assertEquals(Collections.singletonList("soft0@0"), unit.writes);
    }

    @Test public void viewTheCarPickedMeanwhileIsKept() throws Exception {
        CameraViewTool.Unit360 moving = new CameraViewTool.Unit360() {
            @Override public void write(int id, int value) { unit.write(id, value); }
            @Override public int indication() { return unit.now >= 500 ? 11 : REAR_IND; }
            @Override public void pause(long ms) { unit.pause(ms); }
            @Override public boolean cancelled() { return false; }
            @Override public boolean canCancel() { return true; }
        };
        CameraViewTool.request(moving, true, FRONT, FRONT_IND);
        assertEquals(1, unit.writes.size());
    }

    @Test public void withoutACancelFileNothingIsWrittenTwice() throws Exception {
        unit.obeys = 0;
        unit.canCancel = false;
        front();
        assertEquals(1, unit.writes.size());
    }
}
