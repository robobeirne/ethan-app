package app.aurora.touch

/**
 * Where the grown-ups' lock holds. What leads out of a child's pages or of Simple mode, or takes the downloads along,
 * stands behind the grown-ups' door there: Change server, Sign out, the demo and another account.
 */
internal object Locked {
    fun on(env: TouchEnv, gate: Gate): Boolean = !env.demo && when (gate) {
        Gate.Library -> KidsMode.on || Prefs.simple
        // Whose turn it was is still known when the server ended the sign-in: that opens nothing to a child.
        Gate.SignIn -> env.store.profile != null && (KidsMode.of(env) || Prefs.simple)
        Gate.Profiles -> household(env)
    }

    /** A child has used this device: true also while the server is silent and nobody can say whose profiles there are. */
    fun household(env: TouchEnv): Boolean = Prefs.grownPin.isNotEmpty() || GrownUps.wasAsked(env)
}
