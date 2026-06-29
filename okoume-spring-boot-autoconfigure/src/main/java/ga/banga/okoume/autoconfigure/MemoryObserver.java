package ga.banga.okoume.autoconfigure;

/**
 * Supplies the live "observed" view of a Cloud Run service's memory usage.
 *
 * <p>Deliberately free of any Google Cloud type so {@code RightsizingService} stays decoupled from
 * the optional Monitoring dependency: only the concrete {@link CloudMonitoringObserver} touches GCP.
 */
public interface MemoryObserver {

    /** Never returns {@code null}; degrades to a populated note when data/credentials are missing. */
    RightsizingReport.Observed observe();
}
