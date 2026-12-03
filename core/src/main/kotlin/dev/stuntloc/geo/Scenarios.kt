package dev.stuntloc.geo

/** The four test points the scenario screen offers. Labels live in the app; this module stays UI-free. */
enum class ScenarioKind {
    /** The geofence centre. Should pass. */
    Centre,

    /** One metre inside the boundary. Should pass. */
    InsideEdge,

    /** One metre outside the boundary. Should be refused. */
    OutsideEdge,

    /** Fifty kilometres away. For testing teleport detection. */
    Teleport,
}

data class Scenario(val kind: ScenarioKind, val position: LatLng)

/** How far the teleport point is placed. Far enough that no realistic walk or drive covers it in a second. */
const val TELEPORT_METRES: Double = 50_000.0

/** Margin either side of the boundary for the two edge points. */
const val EDGE_MARGIN_METRES: Double = 1.0

/** Maximum geofence radius accepted (1,000 km). */
const val MAX_RADIUS_METRES: Double = 1_000_000.0

/**
 * The four scenario points for a geofence of [radiusMetres] around [centre].
 *
 * Generated rather than hand-edited: what a tester needs is exactly "centre, just inside, just outside, far away",
 * and computing them from one centre and one radius means they can never drift out of step with each other.
 * The edge points sit due north of the centre; for a circular geofence the bearing does not matter.
 *
 * A radius at or below the margin has no "inside edge" point distinct from the centre, so it is rejected;
 * radii above [MAX_RADIUS_METRES] exceed the supported local-geofence range.
 */
fun scenarios(centre: LatLng, radiusMetres: Double): List<Scenario> {
    require(radiusMetres.isFinite() && radiusMetres > EDGE_MARGIN_METRES && radiusMetres <= MAX_RADIUS_METRES) {
        "radius must be in ($EDGE_MARGIN_METRES, $MAX_RADIUS_METRES] m, was $radiusMetres"
    }
    return listOf(
        Scenario(ScenarioKind.Centre, centre),
        Scenario(ScenarioKind.InsideEdge, destination(centre, 0.0, radiusMetres - EDGE_MARGIN_METRES)),
        Scenario(ScenarioKind.OutsideEdge, destination(centre, 0.0, radiusMetres + EDGE_MARGIN_METRES)),
        Scenario(ScenarioKind.Teleport, destination(centre, 90.0, TELEPORT_METRES)),
    )
}
