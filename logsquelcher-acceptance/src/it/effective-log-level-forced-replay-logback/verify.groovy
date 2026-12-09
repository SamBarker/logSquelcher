def buildLog = new File(basedir, 'build.log').text
def lines = buildLog.split('\n').toList()

// The test fails on purpose, so anything in the build output got there via replay-on-failure.

// The DEBUG event was enabled only by @EffectiveLogLevel, below the backend's INFO level, so it
// can only appear if logsquelcher forced it through carrying the marker — on the same line.
assert lines.any { it.contains('debug-forced-into-output') && it.contains('LOGSQUELCHER_EFFECTIVE_LOG_LEVEL') } :
    "Expected the DEBUG event, enabled only by @EffectiveLogLevel, to be replayed on a line " +
    "carrying the LOGSQUELCHER_EFFECTIVE_LOG_LEVEL marker.\nBuild log:\n${buildLog}"

// The INFO event passed the backend's own level; it must replay without the marker.
assert lines.any { it.contains('info-passes-unmarked') && !it.contains('LOGSQUELCHER_EFFECTIVE_LOG_LEVEL') } :
    "Expected the INFO event to be replayed without the forced marker.\nBuild log:\n${buildLog}"
