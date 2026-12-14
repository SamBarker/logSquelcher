def buildLog = new File(basedir, 'build.log').text
def lines = buildLog.split('\n').toList()

// The test fails on purpose, so anything in the build output got there via replay-on-failure.

// The DEBUG event was enabled only by @EffectiveLogLevel, below the backend's INFO level: it can
// only appear if logsquelcher forced it through carrying the marker — on the same line.
assert lines.any { it.contains('forced debug with kv') && it.contains('LOGSQUELCHER_EFFECTIVE_LOG_LEVEL') } :
    "Expected the forced DEBUG line to carry the LOGSQUELCHER_EFFECTIVE_LOG_LEVEL marker.\n" +
    "Build log:\n${buildLog}"

// Key-value pairs must arrive too, delivered through the log4j2 thread context map.
assert lines.any { it.contains('forced debug with kv') && it.contains('requestId=abc-123') } :
    "Expected the forced DEBUG line to include the replayed key-value pair.\nBuild log:\n${buildLog}"
