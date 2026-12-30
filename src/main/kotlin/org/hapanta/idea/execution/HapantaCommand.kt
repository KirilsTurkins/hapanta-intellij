package org.hapanta.idea.execution

internal enum class HapantaCommand(val id: String, val label: String) {
    RUN("run", "Run"),
    CHECK("check", "Check"),
    BUILD("build", "Build"),
    TEST("test", "Test"),
    INTEGRATION("integration", "Run integration tests"),
    EXPLAIN("explain", "Explain IR"),
    KERNELS("kernels", "Compile kernels to an object file"),
    LIBRARY("library", "Build source library (.hlib)"),
    PACK("pack", "Pack portable application (.hir)"),
    BUNDLE("bundle", "Bundle local Windows application (.exe)"),
    LINT("lint", "Lint"),
    FORMAT_CHECK("fmt", "Check formatting"),
    STANDARD_USED("standard", "List standard library usage"),
    BINDINGS("bindings", "List native bindings in use"),
    VERIFY("verify", "Verify workspace"),
    TASK("task", "Build workspace target"),
    FETCH("fetch", "Restore locked dependencies"),
    CLEAN_PLAN("clean-plan", "Preview workspace cleanup"),
    ;

    val requiresWorkspace get() = this in setOf(VERIFY, TASK, FETCH, CLEAN_PLAN)
    val supportsWorkspace get() = requiresWorkspace || this in setOf(CHECK, BUILD, TEST)
    val acceptsArguments get() = this == RUN || this == INTEGRATION
    val acceptsGrants get() = acceptsArguments || this == BUILD || this == EXPLAIN
    val acceptsDevelopmentOptions get() = this == RUN || this == BUILD || this == EXPLAIN
    val producesArchive get() = this == PACK || this == LIBRARY
    val acceptsOutput get() = producesArchive || this == BUILD || this == BUNDLE || this == KERNELS
    val acceptsRelease get() = this == CHECK || this == BUNDLE || acceptsDevelopmentOptions
    val acceptsGpuMode get() = this == RUN || this == BUILD || this == TEST || this == INTEGRATION
    val operatesOnManifest get() = this == LINT || this == FORMAT_CHECK
    val supportsOptimization
        get() = acceptsGrants || this == TEST || this == VERIFY || this == TASK ||
                this == CHECK || this == KERNELS
    val supportsPlan get() = supportsWorkspace && this != FETCH && this != CLEAN_PLAN

    override fun toString() = label
}
