package dev.oryx.map;
import org.junit.Test;
public final class MapperTest {
    @Test public void clicks(){ClickChecks.run();}
    @Test public void controls(){EngineChecks.simultaneous();}
    @Test public void releaseAndRemap(){EngineChecks.recovery();}
    @Test public void stress(){EngineChecks.random();}
    @Test public void advanced(){EngineChecks.advanced();}
    @Test public void meter(){EngineChecks.metrics();}
}
