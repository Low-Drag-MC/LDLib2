package com.lowdragmc.lowdraglib2.uitest;

import com.lowdragmc.lowdraglib2.uitest.report.RunReport;

/** Follows a run that something else in this client started. Called on the render thread. */
public interface RunListener {

    default void scenarioStarted(String name) {
    }

    default void scenarioFinished(RunReport.ScenarioReport scenario) {
    }

    /** The report is written. A run that hung ends here too, called from the watchdog right before it ends the process. */
    void runFinished(RunReport report);
}
