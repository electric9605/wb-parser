import com.sun.tools.attach.VirtualMachine;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import javax.management.remote.JMXConnectorFactory;
import javax.management.remote.JMXServiceURL;
import org.graalvm.visualvm.lib.jfluid.results.cpu.StackTraceSnapshotBuilder;

/** CPU Sampler VisualVM для локальных рабочих потоков парсера. */
class WorkerSampler {
    public static void main(String[] args) throws Exception {
        var vm = VirtualMachine.attach(args[0]);
        String address;
        try {
            address = vm.startLocalManagementAgent();
        } finally {
            vm.detach();
        }
        try (var connection = JMXConnectorFactory.connect(new JMXServiceURL(address))) {
            var threads = ManagementFactory.newPlatformMXBeanProxy(
                    connection.getMBeanServerConnection(), ManagementFactory.THREAD_MXBEAN_NAME,
                    ThreadMXBean.class);
            var sampler = new StackTraceSnapshotBuilder();
            long start = System.currentTimeMillis();
            Path active = Path.of(args[1]);
            Files.createFile(active);
            while (Files.exists(active)) {
                var workers = Arrays.stream(threads.dumpAllThreads(false, false))
                        .filter(t -> t.getThreadName().startsWith("review-parser-"))
                        .toArray(ThreadInfo[]::new);
                if (workers.length > 0) sampler.addStacktrace(workers, System.nanoTime());
                Thread.sleep(20);
            }
            var profile = sampler.createSnapshot(start).getFlatProfile(-1, 0);
            System.out.println("self_cpu_us\ttotal_cpu_us\tmethod");
            for (int i = 0; i < profile.getNRows(); i++) {
                System.out.printf("%d\t%d\t%s%n", profile.getTimeInMcs1AtRow(i),
                        profile.getTotalTimeInMcs1AtRow(i), profile.getMethodNameAtRow(i));
            }
        }
    }
}
