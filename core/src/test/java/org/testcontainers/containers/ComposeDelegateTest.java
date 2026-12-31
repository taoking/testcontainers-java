package org.testcontainers.containers;

import com.github.dockerjava.api.command.InspectContainerResponse;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.testcontainers.containers.ComposeDelegate.ComposeVersion;
import org.testcontainers.containers.wait.strategy.HostPortWaitStrategy;
import org.testcontainers.containers.wait.strategy.WaitStrategy;
import org.testcontainers.containers.wait.strategy.WaitStrategyTarget;
import org.testcontainers.utility.DockerImageName;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ComposeDelegateTest {

    @Test
    void checksPortsOnceAndPreservesExplicitWaitsInComposeV2() {
        WaitStrategy first = mock(HostPortWaitStrategy.class);
        WaitStrategy last = mock(WaitStrategy.class);
        ComposeContainer compose = new ComposeContainer()
            .withExposedService("web", 8000, first)
            .withExposedService("web", 8080)
            .waitingFor("web", last)
            .withExposedService("web", 1, 9090);

        assertThat(compose)
            .extracting("composeDelegate", InstanceOfAssertFactories.type(ComposeDelegate.class))
            .satisfies(delegate -> {
                assertThat(delegate.getAmbassadorContainer().getExposedPorts()).hasSize(3);
                WaitStrategyTarget target = verifySinglePortWait(delegate, "web-1");
                InOrder order = inOrder(first, target, last);
                order.verify(first).waitUntilReady(target);
                order.verify(target).getLivenessCheckPortNumbers();
                order.verify(last).waitUntilReady(target);
            });
    }

    @Test
    void checksPortsOnceInComposeV1() {
        DockerComposeContainer<?> compose = new DockerComposeContainer<>()
            .withExposedService("web", 8080)
            .withExposedService("web", 1, 9090);

        assertThat(compose)
            .extracting("composeDelegate", InstanceOfAssertFactories.type(ComposeDelegate.class))
            .satisfies(delegate -> verifySinglePortWait(delegate, "web_1"));
    }

    @Test
    void registersDefaultWaitsSeparatelyForEachInstanceAndAfterClear() {
        ComposeDelegate delegate = new ComposeDelegate(
            ComposeVersion.V2,
            List.of(),
            "test",
            "docker",
            DockerImageName.parse("docker:25.0.5")
        );
        delegate.withExposedService("web", 8080);
        delegate.withExposedService("web", 2, 8080);
        verifySinglePortWait(delegate, "web-1");
        verifySinglePortWait(delegate, "web-2");

        delegate.clear();
        delegate.withExposedService("web", 8080);
        verifySinglePortWait(delegate, "web-1");
    }

    private WaitStrategyTarget verifySinglePortWait(ComposeDelegate delegate, String instance) {
        // An empty set of liveness ports lets the configured waits run without opening sockets.
        WaitStrategyTarget target = mock(WaitStrategyTarget.class);
        when(target.getContainerInfo()).thenReturn(new InspectContainerResponse());
        assertThat(delegate)
            .extracting("waitStrategyMap", InstanceOfAssertFactories.map(String.class, WaitStrategy.class))
            .hasEntrySatisfying(instance, strategy -> strategy.waitUntilReady(target));
        verify(target).getLivenessCheckPortNumbers();
        return target;
    }
}
