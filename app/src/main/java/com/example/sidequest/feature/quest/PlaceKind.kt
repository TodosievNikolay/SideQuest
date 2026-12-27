package com.example.sidequest.feature.quest

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.sidequest.R
import com.example.sidequest.domain.adventure.InterestKind
import com.example.sidequest.domain.adventure.QuestPlace

/** What to look for on arrival, when the name alone doesn't tell: "Cat with a tablet" is a sculpture. */
@Composable
internal fun placeKind(place: QuestPlace): String? = when (InterestKind.of(place)) {
    InterestKind.FOUNTAIN -> R.string.place_kind_fountain
    InterestKind.VIEWPOINT -> R.string.place_kind_viewpoint
    InterestKind.ARTWORK -> R.string.place_kind_artwork
    InterestKind.CASTLE -> R.string.place_kind_castle
    InterestKind.CITY_GATE -> R.string.place_kind_gate
    InterestKind.BEACH -> R.string.place_kind_beach
    InterestKind.PIER -> R.string.place_kind_pier
    InterestKind.MARINA -> R.string.place_kind_marina
    InterestKind.LIGHTHOUSE -> R.string.place_kind_lighthouse
    InterestKind.CAPE -> R.string.place_kind_cape
    InterestKind.LAKE -> R.string.place_kind_lake
    InterestKind.BRIDGE -> R.string.place_kind_bridge
    InterestKind.HISTORIC_SHIP -> R.string.place_kind_historic_ship
    InterestKind.MONUMENT -> R.string.place_kind_monument
    InterestKind.RUINS -> R.string.place_kind_ruins
    InterestKind.TOWER -> R.string.place_kind_tower
    InterestKind.MILL -> R.string.place_kind_mill
    InterestKind.MUSEUM -> R.string.place_kind_museum
    InterestKind.THEATRE -> R.string.place_kind_theatre
    InterestKind.CINEMA -> R.string.place_kind_cinema
    InterestKind.LIBRARY -> R.string.place_kind_library
    InterestKind.UNIVERSITY -> R.string.place_kind_university
    InterestKind.BOOKSHOP -> R.string.place_kind_bookshop
    InterestKind.CAFE -> R.string.place_kind_cafe
    InterestKind.MARKET -> R.string.place_kind_market
    InterestKind.RAILWAY_STATION -> R.string.place_kind_railway_station
    InterestKind.HISTORIC_VEHICLE -> R.string.place_kind_historic_vehicle
    InterestKind.STADIUM -> R.string.place_kind_stadium
    InterestKind.ZOO -> R.string.place_kind_zoo
    InterestKind.GARDEN -> R.string.place_kind_garden
    InterestKind.NATURE_RESERVE -> R.string.place_kind_nature_reserve
    InterestKind.HILLTOP -> R.string.place_kind_hilltop
    InterestKind.OBSERVATORY -> R.string.place_kind_observatory
    InterestKind.PARK, InterestKind.SQUARE, null -> null
}?.let { stringResource(it) }?.takeUnless { place.name.contains(it, ignoreCase = true) }

/** Stands in for the photo of a place that has none. */
@DrawableRes
internal fun placeIcon(place: QuestPlace): Int = when (InterestKind.of(place)) {
    InterestKind.PARK, InterestKind.GARDEN, InterestKind.NATURE_RESERVE, InterestKind.ZOO -> R.drawable.ic_place_green
    InterestKind.SQUARE, InterestKind.MARKET -> R.drawable.ic_place_square
    InterestKind.FOUNTAIN -> R.drawable.ic_place_fountain
    InterestKind.BEACH, InterestKind.PIER, InterestKind.MARINA, InterestKind.CAPE, InterestKind.LAKE,
    InterestKind.BRIDGE, InterestKind.HISTORIC_SHIP -> R.drawable.ic_place_water
    InterestKind.ARTWORK, InterestKind.MONUMENT -> R.drawable.ic_place_statue
    InterestKind.MUSEUM, InterestKind.THEATRE, InterestKind.LIBRARY, InterestKind.UNIVERSITY -> R.drawable.ic_place_museum
    InterestKind.VIEWPOINT, InterestKind.HILLTOP -> R.drawable.ic_place_view
    InterestKind.CASTLE, InterestKind.CITY_GATE, InterestKind.RUINS, InterestKind.TOWER, InterestKind.LIGHTHOUSE,
    InterestKind.MILL -> R.drawable.ic_place_castle
    else -> R.drawable.ic_city
}
