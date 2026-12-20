package com.javaprep.enumsannotationsreflection;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReflectionFrameworksTest {

    @Test
    void containerWiresAndDetectsCycles() {
        var ctx = new MyDIContainer().register(MyDIContainer.InMemoryRepository.class, MyDIContainer.EmailNotifier.class, MyDIContainer.UserService.class);
        assertEquals("email:welcome user1", ctx.get(MyDIContainer.UserService.class).welcome(1));
        assertSame(ctx.get(MyDIContainer.UserService.class), ctx.get(MyDIContainer.UserService.class));
        var cyclic = new MyDIContainer().register(MyDIContainer.A.class, MyDIContainer.B.class, MyDIContainer.C.class);
        var e = assertThrows(IllegalStateException.class, () -> cyclic.get(MyDIContainer.B.class));
        assertTrue(e.getMessage().startsWith("circular dependency: B -> C -> A -> B"));
    }

    @Test
    void proxyCachesAndRetries() {
        var target = new MyAopProxy.PriceServiceImpl();
        var svc = MyAopProxy.wrap(target, MyAopProxy.PriceService.class);
        assertEquals(42, svc.flakyStock("x"));
        svc.expensive(2);
        svc.expensive(2);
        assertEquals(1, target.expensiveCalls);
    }

    @Test
    void jsonSerializesRecordsAndCollections() {
        assertEquals("[{\"city\":\"X\",\"zip\":\"1\"}]", MyJsonSerializer.toJson(List.of(new MyJsonSerializer.Address("X", "1"))));
    }

    @Test
    void typesafeEnumSurvivesSerialization() throws Exception {
        assertSame(MyTypesafeEnum.GREEN, MyTypesafeEnum.roundTrip(MyTypesafeEnum.GREEN));
    }
}
