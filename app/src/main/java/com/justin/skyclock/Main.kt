package com.justin.skyclock

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.justin.skyclock.content.HomePage

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            PicoTheme {
                HomePage(Modifier.windowConstraints(
                    minWidth = 990.dp, minHeight = 374.dp,
                    maxWidth = 2700.dp, maxHeight = 1020.dp
                ))
            }
        }
    }
