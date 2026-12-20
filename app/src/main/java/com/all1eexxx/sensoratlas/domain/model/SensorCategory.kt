package com.all1eexxx.sensoratlas.domain.model

import androidx.annotation.StringRes
import com.all1eexxx.sensoratlas.R

enum class SensorCategory(
    @param:StringRes val titleRes: Int,
) {
    SOC_THERMAL(R.string.cat_soc_thermal),
    DISPLAYS(R.string.cat_displays),
    CELLULAR(R.string.cat_cellular),
    WIRELESS(R.string.cat_wireless),
    BATTERY(R.string.cat_battery),
    OPTICS(R.string.cat_optics),
    LOCATION(R.string.cat_location),
    AUDIO_INPUT(R.string.cat_audio_input),
    MOTION(R.string.cat_motion),
    ENVIRONMENT(R.string.cat_environment),
    BIOMETRICS(R.string.cat_biometrics),
    SYSTEM_SECURITY(R.string.cat_system_security),
    USER_DATA(R.string.cat_user_data),
    TOUCH_STYLUS(R.string.cat_touch_stylus),
}
