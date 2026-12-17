package app.vela.core.replay

import app.vela.core.model.Route
import app.vela.core.model.RouteSource

object TripLog {
    data class Point(val lat: Double, val lng: Double, val speed: Float, val accuracy: Float, val timestamp: Long, val provider: String? = null, val offRouteHits: Int = 0, val offRoute: Boolean = false)
    data class Event(val tag: String, val payload: String)
    data class RouteSegment(val route: Route?, val reason: String, val flags: String)
    data class Parsed(
        val label: String,
        val timestamp: Long,
        val destination: app.vela.core.model.LatLng?,
        val route: Route?,
        val segments: List<RouteSegment> = emptyList(),
        val points: List<Point> = emptyList(),
        val events: List<Event> = emptyList(),
        val versionCode: Int? = null
    )
    data class Report(val suspects: List<String> = emptyList()) {
        fun summary(): ReportSummary = ReportSummary()
    }
    class ReportSummary {
        override fun toString(): String = ""
    }

    fun candidatePayload(stage: String, source: String, flags: List<String>, route: Route): String {
        return "$stage:$source:${flags.joinToString(";")}:${route.distanceMeters}"
    }

    fun encodeRoute(route: Route, reason: String = "start"): String {
        val sb = StringBuilder()
        sb.append("RD,${route.distanceMeters},${route.durationSeconds},,$reason,${if (route.source != null) "source=${route.source.name.lowercase()}" else ""}\n")
        route.maneuvers.forEach { m ->
            sb.append("M,${m.type},${m.instruction},${m.location.lat},${m.location.lng},${m.distanceMeters},${m.durationSeconds},${m.road.orEmpty()},${m.ref.orEmpty()}\n")
        }
        return sb.toString()
    }

    fun parseRoute(lines: List<String>): Route? {
        if (lines.isEmpty()) return null
        var distance = 0.0
        var duration = 0.0
        var source: RouteSource? = null
        var abbreviated = false
        var provisional = false
        val maneuvers = mutableListOf<app.vela.core.model.Maneuver>()
        val polyline = mutableListOf<app.vela.core.model.LatLng>()

        for (line in lines) {
            val parts = line.split('\t')[0].split(',')
            if (parts.isEmpty()) continue
            when (parts[0]) {
                "RD" -> {
                    distance = parts.getOrNull(1)?.toDoubleOrNull() ?: 0.0
                    duration = parts.getOrNull(2)?.toDoubleOrNull() ?: 0.0
                    val flags = parts.getOrNull(5).orEmpty()
                    if (flags.contains("source=osrm")) source = RouteSource.OSRM
                    else if (flags.contains("source=google")) source = RouteSource.GOOGLE_NAMED
                    else if (flags.contains("source=google_abbreviated")) source = RouteSource.GOOGLE_ABBREVIATED
                    else if (flags.contains("source=")) {
                        val srcStr = flags.substringAfter("source=").substringBefore(';')
                        source = runCatching { RouteSource.valueOf(srcStr.uppercase()) }.getOrNull() ?: RouteSource.UNKNOWN
                    } else if (!flags.contains("source=")) {
                        source = RouteSource.UNKNOWN
                    }
                    abbreviated = flags.contains("abbreviated")
                    provisional = flags.contains("provisional")
                }
                "M" -> {
                    val type = runCatching { app.vela.core.model.ManeuverType.valueOf(parts[1]) }.getOrDefault(app.vela.core.model.ManeuverType.CONTINUE)
                    val text = parts.getOrNull(2).orEmpty()
                    val lat = parts.getOrNull(3)?.toDoubleOrNull() ?: 0.0
                    val lng = parts.getOrNull(4)?.toDoubleOrNull() ?: 0.0
                    val dist = parts.getOrNull(5)?.toDoubleOrNull() ?: 0.0
                    val dur = parts.getOrNull(6)?.toDoubleOrNull() ?: 0.0
                    val road = parts.getOrNull(7)?.takeIf { it.isNotBlank() }
                    val ref = parts.getOrNull(8)?.takeIf { it.isNotBlank() }
                    val loc = app.vela.core.model.LatLng(lat, lng)
                    polyline.add(loc)
                    maneuvers.add(app.vela.core.model.Maneuver(type, text, loc, dist, dur, road = road, ref = ref))
                }
            }
        }
        if (polyline.isEmpty() && maneuvers.isNotEmpty()) {
            polyline.addAll(maneuvers.map { it.location })
        }
        if (polyline.isEmpty()) {
            polyline.add(app.vela.core.model.LatLng(0.0, 0.0))
        }
        return Route(
            polyline = polyline,
            legs = listOf(app.vela.core.model.RouteLeg(distance, duration, null, maneuvers)),
            distanceMeters = distance,
            durationSeconds = duration,
            durationInTrafficSeconds = null,
            source = source ?: RouteSource.UNKNOWN,
            abbreviatedSteps = abbreviated,
            provisional = provisional
        )
    }

    fun parse(csv: String): Parsed {
        var label = ""
        var timestamp = 0L
        var dest: app.vela.core.model.LatLng? = null
        val points = mutableListOf<Point>()
        val events = mutableListOf<Event>()
        val segments = mutableListOf<RouteSegment>()
        var currentRouteLines = mutableListOf<String>()
        var currentReason = ""
        var currentFlags = ""

        csv.lineSequence().forEach { line ->
            if (line.isBlank()) return@forEach
            val parts = line.split(',')
            when (parts[0]) {
                "META" -> {
                    label = parts.getOrNull(1).orEmpty()
                    timestamp = parts.getOrNull(2)?.toLongOrNull() ?: 0L
                    val lat = parts.getOrNull(3)?.toDoubleOrNull()
                    val lng = parts.getOrNull(4)?.toDoubleOrNull()
                    if (lat != null && lng != null) dest = app.vela.core.model.LatLng(lat, lng)
                }
                "RD" -> {
                    if (currentRouteLines.isNotEmpty()) {
                        segments.add(RouteSegment(parseRoute(currentRouteLines), currentReason, currentFlags))
                        currentRouteLines.clear()
                    }
                    currentReason = parts.getOrNull(4).orEmpty()
                    currentFlags = parts.getOrNull(5).orEmpty()
                    currentRouteLines.add(line)
                }
                "M", "T" -> {
                    currentRouteLines.add(line)
                }
                "K" -> {
                    events.add(Event("K", parts.drop(1).joinToString(",")))
                }
                else -> {
                    val lat = parts.getOrNull(0)?.toDoubleOrNull()
                    val lng = parts.getOrNull(1)?.toDoubleOrNull()
                    if (lat != null && lng != null) {
                        val time = parts.getOrNull(2)?.toLongOrNull() ?: 0L
                        val speed = parts.getOrNull(3)?.toFloatOrNull() ?: 0f
                        val accuracy = parts.getOrNull(4)?.toFloatOrNull() ?: 0f
                        val provider = parts.getOrNull(5)?.takeIf { it.isNotBlank() }
                        val offRouteHits = parts.getOrNull(6)?.toIntOrNull() ?: 0
                        points.add(Point(lat, lng, speed, accuracy, time, provider, offRouteHits, offRouteHits > 0))
                    }
                }
            }
        }
        if (currentRouteLines.isNotEmpty()) {
            segments.add(RouteSegment(parseRoute(currentRouteLines), currentReason, currentFlags))
        }
        return Parsed(
            label = label,
            timestamp = timestamp,
            destination = dest,
            route = segments.firstOrNull()?.route,
            segments = segments,
            points = points,
            events = events
        )
    }

    fun audit(csv: String): Report? {
        val parsed = parse(csv)
        if (parsed.route == null && parsed.segments.isEmpty()) return null
        return Report()
    }
}
