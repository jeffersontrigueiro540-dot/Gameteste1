package dev.oryx.map;
import static org.junit.Assert.*;
import org.junit.Test;

public class WindowPolicyTest {
    @Test public void desktopFrame() {
        assertArrayEquals(new int[]{0,0,1920,1080}, WindowPolicy.visible(-8,-4,1928,1084,1920,1080));
        assertArrayEquals(new int[]{200,62,1280,660}, WindowPolicy.visible(200,62,1520,660,1280,720));
        assertNull(WindowPolicy.visible(1930,0,2200,999,1920,1080));
        assertNull(WindowPolicy.visible(0,0,99,600,1920,1080));
    }
    @Test public void monitorSelection() {
        assertTrue(WindowPolicy.priority(true,false,false,false,false) >
                   WindowPolicy.priority(false,true,false,true,true));
        assertTrue(WindowPolicy.priority(true,true,false,false,true) >
                   WindowPolicy.priority(true,true,false,false,false));
        assertEquals(-1,WindowPolicy.priority(false,false,false,true,true));
        assertEquals(-1,WindowPolicy.priority(false,true,true,true,true));
        assertEquals(-1,WindowPolicy.priority(true,true,true,true,true));
    }
    @Test public void collapsedKeyboard() {
        assertFalse(WindowPolicy.blocksInput(false,1280,0,160));
        assertFalse(WindowPolicy.blocksInput(false,1280,100,320));
        assertTrue(WindowPolicy.blocksInput(false,1280,315,160));
        assertTrue(WindowPolicy.blocksInput(true,1280,0,160));
    }
}
