def buildLog = new File(basedir, 'build.log').text

// The test fails on purpose. slf4j-simple ignores markers, so the DEBUG event cannot be
// replayed and logsquelcher must say so — including the configuration a real backend would need.

assert buildLog.contains('LOGSQUELCHER_EFFECTIVE_LOG_LEVEL') :
    "Expected the caveat naming the LOGSQUELCHER_EFFECTIVE_LOG_LEVEL marker when the " +
    "backend cannot accept a forced event.\nBuild log:\n${buildLog}"

assert buildLog.contains('MarkerFilter') :
    "Expected the caveat to include the marker filter configuration snippet.\n" +
    "Build log:\n${buildLog}"

assert !buildLog.contains('debug-that-cannot-be-replayed') :
    "The DEBUG event must not appear: slf4j-simple drops the forced event.\n" +
    "Build log:\n${buildLog}"
