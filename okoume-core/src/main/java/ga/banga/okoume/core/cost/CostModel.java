package ga.banga.okoume.core.cost;

import java.util.EnumMap;
import java.util.Map;

/**
 * Estimates monthly Cloud Run cost from a traffic profile and a pricing table.
 *
 * <p>Modelling assumptions (kept deliberately simple and surfaced to the user as such):
 * <ul>
 *   <li>instance-seconds = idle min-instances + request-processing time (the latter divided by
 *       concurrency);</li>
 *   <li>vCPU-seconds = instance-seconds &times; vCPU; GiB-seconds = instance-seconds &times; memoryGiB;</li>
 *   <li>the free tier is applied per dimension.</li>
 * </ul>
 * The exact figure is an order of magnitude; the robust output is {@link CostEstimate#dominantDriver()}.
 */
public final class CostModel {

    private CostModel() {
    }

    public static CostEstimate estimate(CostInputs inputs, Pricing pricing) {
        double instanceSeconds = inputs.billingMode().instanceSeconds(inputs);
        double vCpuSeconds = instanceSeconds * inputs.vCpu();
        double gibSeconds = instanceSeconds * inputs.memoryGib();

        // Post-free-tier billable amounts.
        double billableVcpu = Math.max(0, vCpuSeconds - pricing.freeVcpuSeconds());
        double billableGib = Math.max(0, gibSeconds - pricing.freeGibSeconds());
        double billableRequests = Math.max(0, inputs.requestsPerMonth() - pricing.freeRequests());

        double cpuUsd = billableVcpu * pricing.vcpuRatePerSecond();
        double memoryUsd = billableGib * pricing.gibRatePerSecond();
        double requestsUsd = (billableRequests / 1_000_000.0) * pricing.requestRatePerMillion();
        double totalUsd = cpuUsd + memoryUsd + requestsUsd;

        // Pre-free-tier "pressure" used to determine the dominant driver and shares.
        double rawCpu = vCpuSeconds * pricing.vcpuRatePerSecond();
        double rawMemory = gibSeconds * pricing.gibRatePerSecond();
        double rawRequests = (inputs.requestsPerMonth() / 1_000_000.0) * pricing.requestRatePerMillion();
        double rawTotal = rawCpu + rawMemory + rawRequests;

        Map<CostDriver, Double> shares = new EnumMap<>(CostDriver.class);
        if (rawTotal > 0) {
            shares.put(CostDriver.CPU, rawCpu / rawTotal);
            shares.put(CostDriver.MEMORY, rawMemory / rawTotal);
            shares.put(CostDriver.REQUESTS, rawRequests / rawTotal);
        } else {
            shares.put(CostDriver.CPU, 0.0);
            shares.put(CostDriver.MEMORY, 0.0);
            shares.put(CostDriver.REQUESTS, 0.0);
        }

        CostDriver dominant = dominantOf(rawCpu, rawMemory, rawRequests);

        return new CostEstimate(totalUsd, cpuUsd, memoryUsd, requestsUsd, dominant, shares);
    }

    private static CostDriver dominantOf(double cpu, double memory, double requests) {
        if (cpu >= memory && cpu >= requests) {
            return CostDriver.CPU;
        }
        return memory >= requests ? CostDriver.MEMORY : CostDriver.REQUESTS;
    }
}
