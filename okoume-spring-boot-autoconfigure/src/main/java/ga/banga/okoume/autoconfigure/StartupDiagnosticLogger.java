package ga.banga.okoume.autoconfigure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;

/**
 * Logs the right-sizing diagnostic once the application is ready.
 *
 * <p>Deliberately separates <em>Mesuré</em> (read from the runtime — exact) from
 * <em>Estimation</em> (the buildpack-default what-if and the cost — with error bars), so the log
 * never presents the 250-thread what-if as the app's actual state.
 */
public class StartupDiagnosticLogger implements ApplicationListener<ApplicationReadyEvent> {

    private static final Logger log = LoggerFactory.getLogger("ga.banga.okoume");

    private final RightsizingService service;

    public StartupDiagnosticLogger(RightsizingService service) {
        this.service = service;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        RightsizingReport report = service.report();
        RightsizingReport.Measured m = report.measured();
        RightsizingReport.WhatIf w = report.estimated().whatIf();
        RightsizingReport.CostView c = report.estimated().cost();

        log.info("Okoumé : Mesuré — limite {} | heap réel {} | metaspace mesuré {} | threads vivants {} | classes {}",
                m.memoryLimit(), m.actualMaxHeap(), m.actualMaxMetaspace(), m.liveThreadCount(), m.loadedClassCount());

        String estimate = String.format(
                "Okoumé : Estimation (what-if buildpack, %d threads) — heap %s, risque %s",
                w.threadCountAssumed(), w.computedHeap(), w.oomRisk());
        if ("HIGH".equals(w.oomRisk())) {
            log.warn("{}", estimate);
            log.warn("Okoumé :   Reco {} -> {} | heap projeté {}",
                    report.suggestion().action(), report.suggestion().options(), w.projectedHeapAfterFix());
        } else {
            log.info("{}", estimate);
        }

        log.info("Okoumé : Coût estimé (ordre de grandeur) : ~{} {} / mois — moteur dominant : {} ({}%)",
                c.estPerMonth(), c.currency(), c.dominantDriver(),
                Math.round(report.estimated().cost().breakdown()
                        .getOrDefault(c.dominantDriver().toLowerCase(), 0.0) * 100));
    }
}
