package app.aurora.silo.discover

/**
 * The official mark of a network, a studio or a kids' maker, by the name its tile carries.
 *
 * The app stores no artwork: each entry is the path of a logo on TMDB's image server, the same
 * server the posters come from. The server recolours the logo to white with grey shading on
 * request, so one mark sits on a tile of any colour. A brand with no entry keeps its name in
 * type, and so does a tile whose logo fails to load.
 */
object BrandArt {
    private const val HOST = "https://image.tmdb.org/t/p/"

    /** White with grey shading, wide enough for the largest tile on a 1080p screen. */
    private const val LOOK = "w500_filter(duotone,ffffff,bababa)"

    private val paths: Map<String, String> = listOf(
        // Streaming
        "Netflix" to "/wwemzKWzjKYJFfCeiB57q3r4Bcm.png",
        "Disney+" to "/gJ8VX6JSu3ciXHuC2dDGAo2lvwM.png",
        "Prime Video" to "/ifhbNuuVnlwYy5oXA5VIb2YR8AZ.png",
        "Apple TV" to "/4KAy34EHvRM25Ih8wb82AuGU7zJ.png",
        "Hulu" to "/pqUTCleNUiTLAVlelGxUgWn1ELh.png",
        "Paramount+" to "/fi83B1oztoS47xxcemFdPMhIzK.png",
        "Peacock" to "/gIAcGTjKKr0KOHL5s4O36roJ8p7.png",
        "Discovery+" to "/1D1bS3Dyw4ScYnFWTlBOvJXC3nb.png",
        // Channels
        "HBO" to "/tuomPhY2UtuPTqqFnKMVHvSb724.png",
        "NBC" to "/o3OedEP0f9mfZr33jz2BfXOUK5.png",
        "ABC" to "/ndAvF4JLsliGreX87jAc9GdjmJY.png",
        "CBS" to "/nm8d7P7MJNiBLdgIzUK0gkuEA4r.png",
        "FOX" to "/1DSpHrWyOORkL9N2QHX7Adt31mQ.png",
        "The CW" to "/ge9hzeaU7nMtQ4PjkFlc68dGAJ9.png",
        "AMC" to "/pmvRmATOCaDykE6JrVoeYxlFHw3.png",
        "Showtime" to "/Allse9kbjiP6ExaQrnSpIhkurEi.png",
        "Starz" to "/8GJjw3HHsAJYwIWKIPBPfqMxlEa.png",
        "Cinemax" to "/6mSHSquNpfLgDdv6VnOOvC5Uz2h.png",
        "Adult Swim" to "/9AKyspxVzywuaMuZ1Bvilu8sXly.png",
        "Cartoon Network" to "/c5OC6oVCg6QP4eqzW6XIq17CQjI.png",
        "Nickelodeon" to "/ikZXxg6GnwpzqiZbRPhJGaZapqB.png",
        // Studios
        "Disney" to "/wdrCwmRnLFJhEoH8GSfymY85KHT.png",
        "Warner Bros." to "/ky0xOc5OrhzkZ1N6KyUxacfQsCk.png",
        "Universal" to "/8lvHyhjr8oUKOOy2dKXoALWKdp0.png",
        "Paramount" to "/fycMZt242LVjagMByZOLUGbCvv3.png",
        "Sony Pictures" to "/GagSvqWlyPdkFHMfQ3pNq6ix9P.png",
        "20th Century" to "/h0rjX5vjW5r8yEnUBStFarjcLT4.png",
        "DreamWorks Pictures" to "/vru2SssLX3FPhnKZGtYw00pVIS9.png",
        "Pixar" to "/1TjvGVDMYsj6JBxOAkUHpPEwLf7.png",
        "Marvel Studios" to "/hUzeosd33nzE5MCNsZxCGEKTXaQ.png",
        "DC" to "/2Tc1P3Ac8M479naPp1kYT3izLS5.png",
        "A24" to "/1ZXsGaFPgrgS6ZZGS37AqD5uU12.png",
    ).associate { (name, path) -> Networks.fold(name) to path }

    /** Tests and previews put their own picture in a brand's place: a name in, an address out. */
    @Volatile var standIn: ((String) -> String?)? = null

    /** How many brands have a mark. */
    val size: Int get() = paths.size

    /** The brands with a mark, each name folded as [Networks] folds one. */
    internal val names: Set<String> get() = paths.keys

    fun has(name: String): Boolean = Networks.fold(name) in paths

    /** Where the logo of [name] loads from, or null when the brand keeps its name in type. */
    fun logo(name: String): String? {
        standIn?.let { return it(name) }
        return paths[Networks.fold(name)]?.let { HOST + LOOK + it }
    }
}
