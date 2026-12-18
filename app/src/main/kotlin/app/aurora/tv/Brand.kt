package app.aurora.tv

/**
 * The name this build goes by. One codebase ships under several names: each
 * brands/<key>.properties file in the project root is one of them.
 */
object Brand {
    /** The full name on screen. */
    const val NAME: String = BuildConfig.BRAND_NAME
    /** The word beside the logo on the sign-in pages. */
    const val MARK: String = BuildConfig.BRAND_MARK
    /** A second word after [MARK], drawn in the accent colour. Empty for a one-word name. */
    const val TAG: String = BuildConfig.BRAND_TAG
    /** Lower-case key: the link scheme (key://item/<id>) and the prefix of everything the app stores. */
    const val KEY: String = BuildConfig.BRAND_KEY
    /** The GitHub repository whose releases update this build, as owner/name. Empty: no in-app updates. */
    const val UPDATE_REPO: String = BuildConfig.UPDATE_REPO
    /** False in a store build: the store updates the app, and Settings shows no update lines. */
    val UPDATES: Boolean = UPDATE_REPO.isNotEmpty()
    /** The Downloader app's code for this build's newest APK, or empty: a second way in when the in-app install fails. */
    const val DOWNLOADER: String = BuildConfig.DOWNLOADER_CODE
    /** A server address built into this build, or empty. Debug builds never carry one. */
    val SERVER: String = if (BuildConfig.USE_BRAND_SERVER) BuildConfig.BRAND_SERVER else ""
}
