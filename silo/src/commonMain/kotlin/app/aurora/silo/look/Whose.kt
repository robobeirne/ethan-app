package app.aurora.silo.look

/** "Alex’s", and "James’" and "Kids’": a name which ends in an s takes the apostrophe alone. */
fun whose(name: String): String = if (name.endsWith("s", ignoreCase = true)) "$name’" else "$name’s"
