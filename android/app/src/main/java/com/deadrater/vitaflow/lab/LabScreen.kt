package com.deadrater.vitaflow.lab

enum class LabScreen {
    HOME, HEALTH, FOOD, AI, NUTRITION, BENCHMARK, CLOUD, DEBUG;

    companion object {
        val modules: List<LabScreen> = entries.filter { it != HOME }
        fun fromRoute(route: String): LabScreen =
            entries.firstOrNull { it.name == route } ?: HOME
    }
}
