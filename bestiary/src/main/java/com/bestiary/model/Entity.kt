package com.bestiary.model

import androidx.compose.ui.graphics.Color

/** How sure science is that a thing exists. */
enum class Certainty(val label: String, val blurb: String, val level: Int, val color: Color) {
    Observed("Observed", "We have seen it, directly or by its light.", 4, Color(0xFF8FE3C4)),
    Inferred("Inferred", "We see its effects, but not the thing itself.", 3, Color(0xFF9CC7FF)),
    Theoretical("Theoretical", "Known physics allows it. No one has found one.", 2, Color(0xFFC6A8FF)),
    Speculative("Speculative", "At the edge of the possible, or beyond it.", 1, Color(0xFFFF9FC0)),
}

/** How a specimen is drawn. */
enum class Look {
    BlackHole, Quasar, DisklessBlackHole, PrimordialBlackHole, WhiteHole, Wormhole,
    Pulsar, Magnetar, WhiteDwarf, RedSupergiant, QuarkStar, BosonStar, Gravastar,
    RoguePlanet, IcePlanet, Oumuamua, DarkHalo, PlanckStar, CosmicString,
    DysonSphere, FalseVacuum, BoltzmannBrain,
    EtaCarinae, BrownDwarf, LavaWorld, Kilonova, ThorneZytkow, DarkStar, Matrioshka, WarpBubble,
}

/** A familiar thing to stand an entity beside. Diameters in metres. */
/** How a familiar thing is drawn. */
enum class Art {
    Proton, Nucleus, Atom, Dna, Virus, BloodCell, Sand, Football, Person, Whale, Eiffel, Burj, Everest,
    City, Hurricane, Moon, Mercury, Mars, Venus, Earth, Neptune, Uranus, Saturn, Jupiter, Sun, Orbit,
    OortCloud, Orion, MilkyWay, Andromeda, LocalGroup, Laniakea, Universe,
}

/** A familiar thing to stand an entity beside. Diameters in metres (for a figure or building, its height). */
data class Reference(val name: String, val diameterM: Double, val isOrbit: Boolean = false, val art: Art = Art.Orbit)

data class Entity(
    val id: String,
    val name: String,
    val kind: String,
    val certainty: Certainty,
    val look: Look,
    /** Representative diameter in metres, for the scale dive. */
    val diameterM: Double,
    val size: String,
    val mass: String,
    val distance: String,
    val hook: String,
    val humanTerms: List<String>,
    val ifYouWereThere: String,
    val howWeKnow: String,
    val compare: Reference?,
    /** Signature colour for glows and accents. */
    val accent: Color,
    val inScale: Boolean = true,
)

object References {
    val proton = Reference("A proton", 1.7e-15, art = Art.Proton)
    val atom = Reference("A hydrogen atom", 1.06e-10, art = Art.Atom)
    val football = Reference("A football", 0.22, art = Art.Football)
    val human = Reference("A person", 1.7, art = Art.Person)
    val eiffel = Reference("The Eiffel Tower", 330.0, art = Art.Eiffel)
    val sanFrancisco = Reference("San Francisco", 11_000.0, art = Art.City)
    val manhattan = Reference("Manhattan (length)", 21_600.0, art = Art.City)
    val london = Reference("Greater London", 50_000.0, art = Art.City)
    val earth = Reference("Earth", 1.2742e7, art = Art.Earth)
    val jupiter = Reference("Jupiter", 1.3982e8, art = Art.Jupiter)
    val sun = Reference("The Sun", 1.3927e9, art = Art.Sun)
    val mercuryOrbit = Reference("Mercury's orbit", 1.158e11, isOrbit = true)
    val earthOrbit = Reference("Earth's orbit", 2.992e11, isOrbit = true)
    val jupiterOrbit = Reference("Jupiter's orbit", 1.557e12, isOrbit = true)
    val neptuneOrbit = Reference("Neptune's orbit", 9.0e12, isOrbit = true)
    val plutoOrbit = Reference("Pluto's orbit", 1.18e13, isOrbit = true)
    val milkyWay = Reference("The Milky Way's disc", 9.5e20, art = Art.MilkyWay)
    val universe = Reference("The observable universe", 8.8e26, art = Art.Universe)

    /** Landmarks that line the scale dive. */
    val ladder = listOf(
        proton,
        Reference("A gold nucleus", 1.4e-14, art = Art.Nucleus),
        atom,
        Reference("DNA's double helix", 2.0e-9, art = Art.Dna),
        Reference("A virus", 1.2e-7, art = Art.Virus),
        Reference("A red blood cell", 7.5e-6, art = Art.BloodCell),
        Reference("A grain of sand", 5.0e-4, art = Art.Sand),
        football,
        human,
        Reference("A blue whale", 25.0, art = Art.Whale),
        eiffel,
        Reference("Burj Khalifa", 828.0, art = Art.Burj),
        Reference("Mount Everest", 8_849.0, art = Art.Everest),
        sanFrancisco,
        Reference("A hurricane", 6.0e5, art = Art.Hurricane),
        Reference("The Moon", 3.474e6, art = Art.Moon),
        Reference("Mercury", 4.879e6, art = Art.Mercury),
        Reference("Mars", 6.779e6, art = Art.Mars),
        Reference("Venus", 1.2104e7, art = Art.Venus),
        earth,
        Reference("Neptune", 4.9528e7, art = Art.Neptune),
        Reference("Uranus", 5.1118e7, art = Art.Uranus),
        jupiter,
        Reference("Saturn and its rings", 2.73e8, art = Art.Saturn),
        sun,
        earthOrbit,
        neptuneOrbit,
        Reference("The Oort cloud", 1.9e16, art = Art.OortCloud),
        Reference("The nearest star (distance)", 4.0e16, isOrbit = true),
        Reference("The Orion Nebula", 2.3e17, art = Art.Orion),
        milkyWay,
        Reference("The Andromeda Galaxy", 1.44e21, art = Art.Andromeda),
        Reference("The Local Group", 9.5e22, art = Art.LocalGroup),
        Reference("The Laniakea Supercluster", 4.9e24, art = Art.Laniakea),
        universe,
    )
}

object Bestiary {
    val all: List<Entity> = listOf(
        // ─────────────── Observed ───────────────
        Entity(
            id = "sgra", name = "Sagittarius A*", kind = "Supermassive black hole",
            certainty = Certainty.Observed, look = Look.BlackHole,
            diameterM = 2.54e10,
            size = "Horizon ≈ 25 million km across", mass = "4.3 million Suns", distance = "26,700 light-years",
            hook = "The dark heart of our own galaxy.",
            humanTerms = listOf(
                "Four million Suns packed into a sphere that would fit inside Mercury's orbit.",
                "The star S2 whips around it every 16 years, at up to 2.5% of the speed of light.",
                "The light we see from its surroundings left when mammoths still walked the Earth.",
            ),
            ifYouWereThere = "A black hole this large has gentle tides at its edge. You could cross the horizon without feeling a thing. To anyone watching from outside, though, you would slow, redden and freeze at the boundary forever.",
            howWeKnow = "Astronomers tracked stars orbiting an invisible mass for nearly 30 years, work that won the 2020 Nobel Prize. In 2022 the Event Horizon Telescope photographed its shadow.",
            compare = References.mercuryOrbit, accent = Color(0xFFFFA24C),
        ),
        Entity(
            id = "m87", name = "M87*", kind = "Supermassive black hole",
            certainty = Certainty.Observed, look = Look.Quasar,
            diameterM = 3.8e13,
            size = "Horizon ≈ 38 billion km across", mass = "6.5 billion Suns", distance = "55 million light-years",
            hook = "The first black hole ever photographed.",
            humanTerms = listOf(
                "Its event horizon is about three times wider than Pluto's entire orbit.",
                "It fires a jet of plasma 5,000 light-years long at nearly the speed of light.",
                "Its 2019 portrait needed a telescope the size of the Earth, built from eight observatories.",
            ),
            ifYouWereThere = "The jet would vaporise anything in its path. Drifting in from the side, you would see the whole sky folded into rings around a perfect darkness.",
            howWeKnow = "The Event Horizon Telescope imaged its glowing ring and shadow in 2019. Its jet has been seen since 1918.",
            compare = References.plutoOrbit, accent = Color(0xFFFFB15C),
        ),
        Entity(
            id = "ton618", name = "TON 618", kind = "Ultramassive black hole",
            certainty = Certainty.Observed, look = Look.Quasar,
            diameterM = 2.4e14,
            size = "Horizon ≈ 1,600 times the Earth–Sun distance", mass = "Tens of billions of Suns", distance = "Light left it 10.8 billion years ago",
            hook = "One of the heaviest things ever weighed.",
            humanTerms = listOf(
                "Its event horizon is more than twenty times wider than Neptune's orbit.",
                "The quasar around it outshines more than 100 trillion Suns.",
                "The light reaching us now set out before the Sun was born.",
            ),
            ifYouWereThere = "The gas spiralling in is hotter and brighter than anything else in its galaxy. You would see the black hole only as a hole in a blinding storm of light.",
            howWeKnow = "Its brightness and the speed of the gas around it, read from its spectrum, give its mass. The method is standard but indirect: estimates range from about 40 to 66 billion Suns.",
            compare = References.neptuneOrbit, accent = Color(0xFF9DB8FF),
        ),
        Entity(
            id = "cygx1", name = "Cygnus X-1", kind = "Stellar black hole",
            certainty = Certainty.Observed, look = Look.BlackHole,
            diameterM = 1.24e5,
            size = "Horizon ≈ 124 km across", mass = "21 Suns", distance = "7,200 light-years",
            hook = "The first object widely accepted as a black hole.",
            humanTerms = listOf(
                "Twenty-one Suns in a ball you could drive across in about an hour.",
                "It is eating a blue supergiant companion that circles it every 5.6 days.",
                "Stephen Hawking bet Kip Thorne it wasn't a black hole in 1974. He conceded in 1990.",
            ),
            ifYouWereThere = "Tides around a small black hole are savage. Long before you reached the horizon, you would be stretched thinner than spaghetti.",
            howWeKnow = "Gas falling in glows in X-rays, and the companion's orbit reveals an unseen mass far too heavy to be a neutron star.",
            compare = References.london, accent = Color(0xFFFF8A3D),
        ),
        Entity(
            id = "crab", name = "Crab Pulsar", kind = "Neutron star",
            certainty = Certainty.Observed, look = Look.Pulsar,
            diameterM = 2.0e4,
            size = "≈ 20 km across", mass = "≈ 1.4 Suns", distance = "6,500 light-years",
            hook = "A star's core, crushed to the size of a city, spinning 30 times a second.",
            humanTerms = listOf(
                "A sugar cube of neutron-star matter would weigh about as much as all of humanity.",
                "Its beams sweep past Earth 30 times every second, like a cosmic lighthouse.",
                "Its birth was recorded by Chinese astronomers in 1054, bright enough to see in daylight for 23 days.",
            ),
            ifYouWereThere = "Gravity at the surface is around 100 billion times Earth's. You would be flattened into a layer thinner than an atom.",
            howWeKnow = "Radio telescopes caught its pulses in 1968. Timing them reveals its spin, and how it is slowly slowing down.",
            compare = References.manhattan, accent = Color(0xFF8CC8FF),
        ),
        Entity(
            id = "magnetar", name = "SGR 1806−20", kind = "Magnetar",
            certainty = Certainty.Observed, look = Look.Magnetar,
            diameterM = 2.0e4,
            size = "≈ 20 km across", mass = "1–2 Suns", distance = "≈ 30,000–50,000 light-years",
            hook = "The strongest magnet in the known universe.",
            humanTerms = listOf(
                "Its magnetic field is around a thousand trillion times stronger than Earth's.",
                "In 2004 it flared, and the blast disturbed Earth's upper atmosphere from across the galaxy.",
                "In a fraction of a second, that flare released more energy than the Sun gives out in 100,000 years.",
            ),
            ifYouWereThere = "Within about a thousand kilometres, the field would distort the atoms in your body. You would not survive the approach.",
            howWeKnow = "Magnetars betray themselves through bursts of X-rays and gamma rays, and through how fast their strong fields brake their spin.",
            compare = References.sanFrancisco, accent = Color(0xFFD28CFF),
        ),
        Entity(
            id = "siriusb", name = "Sirius B", kind = "White dwarf",
            certainty = Certainty.Observed, look = Look.WhiteDwarf,
            diameterM = 1.17e7,
            size = "≈ 11,700 km across", mass = "≈ 1 Sun", distance = "8.6 light-years",
            hook = "A whole Sun's worth of matter, in a ball smaller than Earth.",
            humanTerms = listOf(
                "A teaspoon of it would weigh about as much as two elephants.",
                "It is the faint companion of Sirius, the brightest star in our night sky.",
                "This is how our own Sun will end, in about 5 billion years.",
            ),
            ifYouWereThere = "Surface gravity is about 350,000 times Earth's. The surface glows at roughly 25,000 °C: blue-white, and slowly cooling for the rest of time.",
            howWeKnow = "In 1844 Friedrich Bessel noticed Sirius wobbling around something unseen. The companion itself was first spotted in 1862.",
            compare = References.earth, accent = Color(0xFFCFE3FF),
        ),
        Entity(
            id = "betelgeuse", name = "Betelgeuse", kind = "Red supergiant",
            certainty = Certainty.Observed, look = Look.RedSupergiant,
            diameterM = 1.06e12,
            size = "≈ 1 billion km across", mass = "≈ 15–20 Suns", distance = "≈ 550 light-years",
            hook = "A star so vast it would swallow the inner solar system.",
            humanTerms = listOf(
                "Put it in the Sun's place and its surface would reach past the asteroid belt, almost to Jupiter.",
                "It will explode as a supernova within about 100,000 years, bright enough to see by day.",
                "In 2019–20 it dimmed dramatically: it had coughed out a cloud of dust.",
            ),
            ifYouWereThere = "Its outer layers are thinner than Earth's air. You would drift through a vast, glowing red fog with no surface to stand on.",
            howWeKnow = "It is the red shoulder of Orion, visible to the naked eye. Large telescopes have even resolved its lumpy, boiling disc.",
            compare = References.jupiterOrbit, accent = Color(0xFFFF6A3D),
        ),
        Entity(
            id = "3c273", name = "3C 273", kind = "Quasar",
            certainty = Certainty.Observed, look = Look.Quasar,
            diameterM = 5.2e12,
            size = "Horizon ≈ 35 times the Earth–Sun distance", mass = "≈ 900 million Suns", distance = "2.4 billion light-years",
            hook = "The first quasar ever identified.",
            humanTerms = listOf(
                "It shines about 4 trillion times brighter than the Sun.",
                "A good backyard telescope can see it: light that set out 2.4 billion years ago.",
                "Its jet alone is longer than the Milky Way is wide.",
            ),
            ifYouWereThere = "You would be inside the brightest region of its galaxy, bathed in radiation from gas falling into a black hole.",
            howWeKnow = "In 1963 Maarten Schmidt measured its redshift and realised this 'star' was billions of light-years away, and impossibly bright.",
            compare = References.neptuneOrbit, accent = Color(0xFF8FB0FF),
        ),
        Entity(
            id = "oumuamua", name = "ʻOumuamua", kind = "Interstellar object",
            certainty = Certainty.Observed, look = Look.Oumuamua,
            diameterM = 2.0e2,
            size = "≈ 100–400 m long", mass = "Unknown", distance = "Leaving the solar system",
            hook = "The first visitor we've seen from another star.",
            humanTerms = listOf(
                "Its name is Hawaiian for a messenger from afar, arriving first.",
                "As it left, it sped up slightly with no visible comet tail. The cause is still debated.",
                "It tumbles end over end every seven or eight hours.",
            ),
            ifYouWereThere = "A dark, reddish shard, tumbling silently through the solar system at nearly 90 km per second at its closest to the Sun.",
            howWeKnow = "Its path in 2017 was hyperbolic. It was moving too fast to be held by the Sun, so it had come from interstellar space.",
            compare = References.eiffel, accent = Color(0xFFD9A27A),
        ),
        Entity(
            id = "rogue", name = "Rogue planet", kind = "Free-floating planet",
            certainty = Certainty.Observed, look = Look.RoguePlanet,
            diameterM = 1.2e8,
            size = "Earth- to Jupiter-sized", mass = "Up to about 13 Jupiters", distance = "Throughout the galaxy",
            hook = "Planets with no sun, drifting in eternal night.",
            humanTerms = listOf(
                "Many were flung out of their home systems by gravitational near-misses.",
                "There may be more of them in the Milky Way than there are stars.",
                "Some might keep hidden oceans warm with their own inner heat.",
            ),
            ifYouWereThere = "No sunrise, ever. Just stars in every direction, and the faint glow of your own world's warmth.",
            howWeKnow = "Their gravity briefly magnifies background stars (microlensing), and the James Webb telescope has photographed young ones glowing in Orion.",
            compare = References.earth, accent = Color(0xFF7FA6C9),
        ),
        Entity(
            id = "etacar", name = "Eta Carinae", kind = "Luminous blue variable",
            certainty = Certainty.Observed, look = Look.EtaCarinae,
            diameterM = 5.7e15,
            size = "Its Homunculus nebula is ≈ 0.6 light-years long", mass = "≈ 100 Suns, with a smaller partner", distance = "≈ 7,500 light-years",
            hook = "A star that nearly blew itself apart, and lived.",
            humanTerms = listOf(
                "In the 1840s it flared to become the second-brightest star in the night sky, then faded from view.",
                "The eruption threw off at least ten Suns' worth of gas, which became the twin-lobed Homunculus.",
                "Together, the pair shine millions of times brighter than the Sun.",
            ),
            ifYouWereThere = "The main star would be far too bright to look near, and its wind would rush past at hundreds of kilometres per second.",
            howWeKnow = "Watched by eye since the 1600s and mapped in detail by Hubble. It will very likely end as a supernova one day.",
            compare = References.neptuneOrbit, accent = Color(0xFFFFB98A),
        ),
        Entity(
            id = "luhman16b", name = "Luhman 16B", kind = "Brown dwarf",
            certainty = Certainty.Observed, look = Look.BrownDwarf,
            diameterM = 1.4e8,
            size = "About Jupiter's width", mass = "≈ 28 Jupiters", distance = "6.5 light-years",
            hook = "A failed star with weather: its clouds are molten rock and iron.",
            humanTerms = listOf(
                "Too light to fuse hydrogen like a star, too heavy to count as a planet.",
                "It and its twin are the closest brown dwarfs to the Sun, yet were only found in 2013.",
                "Its patchy clouds of rock and iron droplets shift as it spins, once every five hours.",
            ),
            ifYouWereThere = "It would glow a dull, deep red, nearly 1,000 °C at the cloud tops, with molten iron raining far below.",
            howWeKnow = "Spotted in 2013 by Kevin Luhman in data from NASA's WISE infrared telescope. In 2014 the Very Large Telescope mapped its clouds: the first weather map of a brown dwarf.",
            compare = References.jupiter, accent = Color(0xFFFF7A6A),
        ),
        Entity(
            id = "cancri55e", name = "55 Cancri e", kind = "Lava world",
            certainty = Certainty.Observed, look = Look.LavaWorld,
            diameterM = 2.4e7,
            size = "Nearly twice Earth's width", mass = "≈ 8 Earths", distance = "41 light-years",
            hook = "A planet whose day side is a sea of magma.",
            humanTerms = listOf(
                "A year there lasts less than 18 hours.",
                "It always shows the same face to its star, and that side glows at well over 1,500 °C.",
                "In 2024 the James Webb telescope found signs of a thick atmosphere, perhaps breathed out by the magma.",
            ),
            ifYouWereThere = "Its star would hang huge and unmoving in the sky, over a glowing sea of molten rock.",
            howWeKnow = "Found in 2004 from the wobble of its star. In 2011 it was seen crossing in front of the star, which gave its size.",
            compare = References.earth, accent = Color(0xFFFF8A3A),
        ),
        Entity(
            id = "gw170817", name = "GW170817", kind = "Neutron-star merger",
            certainty = Certainty.Observed, look = Look.Kilonova,
            diameterM = 4.8e4,
            size = "Two stars ≈ 24 km across, touching", mass = "≈ 2.7 Suns, together", distance = "130 million light-years",
            hook = "Two dead stars collided, and we both felt it and saw it.",
            humanTerms = listOf(
                "Detectors on Earth picked up its ripples in spacetime for about 100 seconds as the pair spiralled in.",
                "1.7 seconds after the merger, a burst of gamma rays arrived.",
                "The glowing debris, a kilonova, forged heavy elements such as gold and platinum, perhaps several Earths' worth of gold.",
            ),
            ifYouWereThere = "In the final second the two stars would whirl around each other hundreds of times, nearly touching, at about a third of the speed of light.",
            howWeKnow = "Caught on 17 August 2017 by the LIGO and Virgo gravitational-wave detectors. About 70 observatories then followed its light for weeks.",
            compare = References.london, accent = Color(0xFF9CB8FF),
        ),
        // ─────────────── Inferred ───────────────
        Entity(
            id = "omegacen", name = "Omega Centauri's black hole", kind = "Intermediate-mass black hole",
            certainty = Certainty.Inferred, look = Look.DisklessBlackHole,
            diameterM = 4.8e7,
            size = "Horizon ≈ 48,000 km across", mass = "At least 8,200 Suns", distance = "17,000 light-years",
            hook = "The missing link between star-sized and giant black holes.",
            humanTerms = listOf(
                "Seven stars in the cluster's core move too fast to be held by anything but a hidden heavyweight.",
                "Its horizon would be almost four Earths wide.",
                "Omega Centauri may be the stripped core of a small galaxy the Milky Way swallowed.",
            ),
            ifYouWereThere = "Ten million stars would blaze around you, with one dark point bending their light.",
            howWeKnow = "Twenty years of Hubble images tracked the stars' motions. The 2024 analysis found the fast movers, but the black hole itself is unseen.",
            compare = References.earth, accent = Color(0xFFFFD79A),
        ),
        Entity(
            id = "halo", name = "Dark matter halo", kind = "Invisible mass",
            certainty = Certainty.Inferred, look = Look.DarkHalo,
            diameterM = 1.2e22,
            size = "≈ 1.3 million light-years across", mass = "≈ 1 trillion Suns (in total)", distance = "You are inside it",
            hook = "Most of our galaxy's mass, and we can't see any of it.",
            humanTerms = listOf(
                "It outweighs all the Milky Way's stars and gas many times over.",
                "If it is made of particles, some are passing through you right now.",
                "Without it, galaxies would spin themselves apart.",
            ),
            ifYouWereThere = "You are. Right now.",
            howWeKnow = "Vera Rubin's measurements in the 1970s showed galaxies spin too fast for their visible matter. Gravitational lensing and the cosmic microwave background agree. What it is made of remains unknown.",
            compare = References.milkyWay, accent = Color(0xFF7F8CFF),
        ),
        Entity(
            id = "planet9", name = "Planet Nine", kind = "Hypothetical planet",
            certainty = Certainty.Inferred, look = Look.IcePlanet,
            diameterM = 3.2e7,
            size = "≈ 2–4 times Earth's width", mass = "≈ 5–10 Earths", distance = "≈ 400–800 times the Earth–Sun distance",
            hook = "A world that may be hiding at the edge of our own solar system.",
            humanTerms = listOf(
                "Proposed in 2016 because the orbits of distant icy bodies seem oddly clustered.",
                "One trip around the Sun could take 10,000 to 20,000 years.",
                "From there, the Sun would look like a very bright star.",
            ),
            ifYouWereThere = "A dim, frozen world under a sky where the Sun is just the brightest point among many.",
            howWeKnow = "Only through the orbits of other objects, and that evidence is contested: the clustering may be an artefact of where telescopes have looked.",
            compare = References.earth, accent = Color(0xFF9FD3E6),
        ),
        Entity(
            id = "gaiabh3", name = "Gaia BH3", kind = "Dormant stellar black hole",
            certainty = Certainty.Inferred, look = Look.DisklessBlackHole,
            diameterM = 1.95e5,
            size = "Horizon ≈ 195 km across", mass = "≈ 33 Suns", distance = "≈ 1,900 light-years",
            hook = "The heaviest star-sized black hole known in our galaxy, found by its partner's wobble.",
            humanTerms = listOf(
                "It weighs as much as 33 Suns, yet its horizon is only about 200 km across.",
                "An old giant star circles it once every 11.6 years.",
                "It is the second-closest black hole known to Earth.",
            ),
            ifYouWereThere = "Nothing would glow: it isn't feeding. You'd see a small black disc warping the stars behind it. Its tides would tear you apart long before you reached it.",
            howWeKnow = "Found in 2024 in data from the Gaia space telescope: an old star was swinging around something unseen and very heavy.",
            compare = References.london, accent = Color(0xFFBFD4FF),
        ),
        Entity(
            id = "phoenixa", name = "Phoenix A*", kind = "Ultramassive black hole",
            certainty = Certainty.Inferred, look = Look.BlackHole,
            diameterM = 5.9e14,
            size = "Horizon perhaps 590 billion km across", mass = "Perhaps up to 100 billion Suns", distance = "≈ 5.8 billion light-years",
            hook = "Possibly the heaviest black hole known.",
            humanTerms = listOf(
                "If the estimate is right, its horizon is about 50 times wider than Pluto's orbit.",
                "It sits in the Phoenix Cluster's central galaxy, which makes stars hundreds of times faster than the Milky Way.",
                "Its mass is estimated, not measured, so it may be smaller.",
            ),
            ifYouWereThere = "At its horizon the tides would be gentler than on Earth's surface. You could drift across without feeling a thing.",
            howWeKnow = "Estimated from its host galaxy and the cluster's hot gas. The cluster was found by the South Pole Telescope in 2010. No one has weighed the black hole directly.",
            compare = References.plutoOrbit, accent = Color(0xFFFFC27A),
        ),
        // ─────────────── Theoretical ───────────────
        Entity(
            id = "pbh", name = "Primordial black hole", kind = "Black hole from the Big Bang",
            certainty = Certainty.Theoretical, look = Look.PrimordialBlackHole,
            diameterM = 3.0e-15,
            size = "Possibly smaller than an atom's nucleus", mass = "From an asteroid to many Suns", distance = "Unknown",
            hook = "Black holes born in the first second of time.",
            humanTerms = listOf(
                "One with the mass of a mountain would be smaller than an atomic nucleus.",
                "The smallest would be evaporating today in a final flash of Hawking radiation.",
                "Some physicists wonder whether they make up part of dark matter.",
            ),
            ifYouWereThere = "One could pass straight through the Earth in about a minute, leaving only a faint tremor.",
            howWeKnow = "Not yet. Searches using lensing, gamma rays and gravitational waves have ruled out many mass ranges, but not all.",
            compare = References.proton, accent = Color(0xFFFFE6B0),
        ),
        Entity(
            id = "whitehole", name = "White hole", kind = "Time-reversed black hole",
            certainty = Certainty.Theoretical, look = Look.WhiteHole,
            diameterM = 6.0e4,
            size = "Any size", mass = "Any", distance = "None known",
            hook = "A black hole run backwards: nothing gets in, everything comes out.",
            humanTerms = listOf(
                "Einstein's equations allow them just as readily as black holes.",
                "Some physicists suggest a black hole could, at the end of its life, turn into one.",
                "No path leads in. You could approach forever and never cross its edge.",
            ),
            ifYouWereThere = "Light and matter would pour out of it towards you. Its edge would always stay ahead of you.",
            howWeKnow = "We don't. They are exact solutions of general relativity, but none has ever been observed.",
            compare = References.london, accent = Color(0xFFFFFFFF),
        ),
        Entity(
            id = "quarkstar", name = "Quark star", kind = "Exotic compact star",
            certainty = Certainty.Theoretical, look = Look.QuarkStar,
            diameterM = 1.6e4,
            size = "Perhaps ≈ 16 km across", mass = "≈ 1–2 Suns", distance = "Unconfirmed",
            hook = "So dense that neutrons melt into a soup of free quarks.",
            humanTerms = listOf(
                "It could be slightly smaller than an ordinary neutron star of the same mass.",
                "A few 'too small' neutron stars, like RX J1856.5−3754, were once suggested as candidates.",
                "It might be even stranger than a neutron star: made of 'strange matter'.",
            ),
            ifYouWereThere = "Indistinguishable at first glance from a neutron star. The difference would be in its heart.",
            howWeKnow = "Nuclear physics predicts quark matter at extreme densities, but no confirmed quark star has been found.",
            compare = References.manhattan, accent = Color(0xFFB48CFF),
        ),
        Entity(
            id = "bosonstar", name = "Boson star", kind = "Star of exotic particles",
            certainty = Certainty.Theoretical, look = Look.BosonStar,
            diameterM = 1.0e5,
            size = "Asteroid- to galaxy-sized", mass = "Depends on the particle", distance = "Unknown",
            hook = "A star with no surface, made of particles we've never found.",
            humanTerms = listOf(
                "It would be transparent: you could see straight through it.",
                "It could mimic a black hole in a telescope image.",
                "It would need new particles, such as axions, to exist.",
            ),
            ifYouWereThere = "You could fall right through it, feeling its gravity but touching nothing.",
            howWeKnow = "Theory only. Gravitational waves from colliding boson stars would look subtly different from black holes.",
            compare = References.london, accent = Color(0xFF7CE0D6),
        ),
        Entity(
            id = "gravastar", name = "Gravastar", kind = "Black hole alternative",
            certainty = Certainty.Theoretical, look = Look.Gravastar,
            diameterM = 6.0e4,
            size = "Like a stellar black hole", mass = "Like a stellar black hole", distance = "Unknown",
            hook = "A bubble of dark energy, wrapped in an impossibly thin shell.",
            humanTerms = listOf(
                "Instead of a singularity, its heart would be empty space pushing outwards.",
                "From outside, almost identical to a black hole.",
                "Gravitational-wave 'echoes' after mergers could give one away.",
            ),
            ifYouWereThere = "You would hit a shell of matter denser than anything known, rather than an event horizon.",
            howWeKnow = "Proposed in 2001 by Pawel Mazur and Emil Mottola. Never observed.",
            compare = References.london, accent = Color(0xFF6EE7FF),
        ),
        Entity(
            id = "falsevacuum", name = "False vacuum bubble", kind = "Vacuum decay",
            certainty = Certainty.Theoretical, look = Look.FalseVacuum,
            diameterM = 1.27e7,
            size = "Shown Earth-sized: about 0.02 s old", mass = "—", distance = "Nowhere, we hope",
            hook = "A bubble of different physics, growing at nearly light speed.",
            humanTerms = listOf(
                "If our vacuum is only metastable, a bubble of 'true vacuum' could appear anywhere.",
                "Inside, the laws of physics and chemistry would be different.",
                "Based on the measured Higgs boson, the expected wait is vastly longer than the age of the universe.",
            ),
            ifYouWereThere = "You'd never see it coming: its edge travels at almost the speed of light.",
            howWeKnow = "It follows from the measured masses of the Higgs boson and top quark within the Standard Model, if no new physics intervenes.",
            compare = References.earth, accent = Color(0xFFFF7AD9),
        ),
        Entity(
            id = "tzo", name = "Thorne–Żytkow object", kind = "Star inside a star",
            certainty = Certainty.Theoretical, look = Look.ThorneZytkow,
            diameterM = 1.4e12,
            size = "Perhaps a thousand Suns wide", mass = "A neutron star wrapped in a supergiant", distance = "None confirmed",
            hook = "A red supergiant with a neutron star where its core should be.",
            humanTerms = listOf(
                "One could form when a neutron star sinks into its giant companion.",
                "From outside it would look almost like any other red supergiant.",
                "Its odd nuclear burning should leave traces, such as extra rubidium and molybdenum, on its surface.",
            ),
            ifYouWereThere = "Deep inside, gas would rain onto the neutron star and burn in a thin, furious shell, at over a billion degrees.",
            howWeKnow = "Predicted by Kip Thorne and Anna Żytkow in 1977. A few candidates have been proposed, but none is confirmed.",
            compare = References.jupiterOrbit, accent = Color(0xFFFF7040),
        ),
        Entity(
            id = "darkstar", name = "Dark star", kind = "Dark-matter-powered star",
            certainty = Certainty.Theoretical, look = Look.DarkStar,
            diameterM = 2.0e12,
            size = "Perhaps wider than Earth's orbit", mass = "A few Suns, up to perhaps millions", distance = "Over 13 billion light-years, if any formed",
            hook = "The universe's first stars may have run on dark matter.",
            humanTerms = listOf(
                "In the young universe, dark matter was dense enough to gather inside the first clouds of gas.",
                "If its particles destroy each other when they meet, the heat could hold up a star without fusion.",
                "Such stars would be puffy and cool for their size, and could grow to millions of Suns.",
            ),
            ifYouWereThere = "A vast, soft-edged, blue-white star, perhaps bright enough to outshine a small galaxy.",
            howWeKnow = "Proposed in 2008 by Douglas Spolyar, Katherine Freese and Paolo Gondolo. In 2023 a few objects seen by the James Webb telescope were suggested as candidates; they may simply be early galaxies.",
            compare = References.earthOrbit, accent = Color(0xFFB8CCFF),
        ),
        // ─────────────── Speculative ───────────────
        Entity(
            id = "wormhole", name = "Wormhole", kind = "Spacetime tunnel",
            certainty = Certainty.Speculative, look = Look.Wormhole,
            diameterM = 1.0e3,
            size = "Unknown: shown 1 km wide", mass = "—", distance = "Anywhere to anywhere",
            hook = "A shortcut between two distant places in spacetime.",
            humanTerms = listOf(
                "Einstein and Rosen described a bridge like this in 1935.",
                "Keeping one open would need exotic matter with negative energy, which may not exist.",
                "Looking in, you'd see a different sky, wrapped into a sphere.",
            ),
            ifYouWereThere = "The far side's starlight would ring the mouth, distorted like a reflection in a glass ball.",
            howWeKnow = "General relativity allows them on paper. There is no evidence any exist.",
            compare = References.eiffel, accent = Color(0xFF8FD8FF),
        ),
        Entity(
            id = "cosmicstring", name = "Cosmic string", kind = "Crack in spacetime",
            certainty = Certainty.Speculative, look = Look.CosmicString,
            diameterM = 1.0e-15,
            size = "Thinner than a proton, possibly light-years long", mass = "Enormous per metre", distance = "Unknown",
            hook = "Thin, taut flaws left over from the birth of the universe.",
            humanTerms = listOf(
                "In some models, a single kilometre would weigh roughly as much as the Earth.",
                "A galaxy behind one would appear twice, side by side.",
                "Vibrating loops would ripple space with gravitational waves.",
            ),
            ifYouWereThere = "You would see nothing but a seam in the sky, where every star behind it is doubled.",
            howWeKnow = "Predicted by some theories of the early universe. Searches with lensing and pulsar timing have found none so far.",
            compare = null, accent = Color(0xFFFFE08A), inScale = false,
        ),
        Entity(
            id = "dyson", name = "Dyson sphere", kind = "Alien megastructure",
            certainty = Certainty.Speculative, look = Look.DysonSphere,
            diameterM = 3.0e11,
            size = "≈ Earth's orbit", mass = "Several planets' worth", distance = "None confirmed",
            hook = "A swarm of collectors built around a star to catch all its light.",
            humanTerms = listOf(
                "Proposed by physicist Freeman Dyson in 1960 as something to look for.",
                "Building one around the Sun would mean dismantling whole planets.",
                "Astronomers search for their warm infrared glow. A few odd candidates remain unexplained.",
            ),
            ifYouWereThere = "The sky would be a ceiling of glittering panels, each turned towards a hidden sun.",
            howWeKnow = "We don't. Every candidate so far has a more ordinary likely explanation, such as dust.",
            compare = References.sun, accent = Color(0xFFFFC46B),
        ),
        Entity(
            id = "planckstar", name = "Planck star", kind = "Quantum-gravity core",
            certainty = Certainty.Speculative, look = Look.PlanckStar,
            diameterM = 1.0e-11,
            size = "Perhaps smaller than an atom", mass = "Like a black hole's", distance = "Inside black holes, if anywhere",
            hook = "What might wait at the bottom of a black hole, instead of infinity.",
            humanTerms = listOf(
                "In some quantum-gravity theories, collapse stops at an unimaginable density and bounces.",
                "From inside, the bounce takes a fraction of a second. From outside, billions of years.",
                "Some suggest ancient ones could be bursting now, as flashes of gamma rays or radio waves.",
            ),
            ifYouWereThere = "You would have crossed an event horizon to get here. There would be no way back.",
            howWeKnow = "Proposed in 2014 by Carlo Rovelli and Francesca Vidotto, from loop quantum gravity. Untested.",
            compare = References.atom, accent = Color(0xFFFFF2C0),
        ),
        Entity(
            id = "boltzmann", name = "Boltzmann brain", kind = "Thought experiment",
            certainty = Certainty.Speculative, look = Look.BoltzmannBrain,
            diameterM = 0.15,
            size = "About a brain", mass = "About 1.4 kg", distance = "Anywhere, given eternity",
            hook = "A mind that flickers into existence from pure chance.",
            humanTerms = listOf(
                "Given infinite time, random fluctuations could assemble a single conscious brain.",
                "If such brains outnumbered ordinary observers, you'd probably be one.",
                "Cosmologists use this as a warning sign that a theory has gone wrong.",
            ),
            ifYouWereThere = "There's no 'there'. That is the unsettling part.",
            howWeKnow = "It isn't something to find. It is a puzzle named after the physicist Ludwig Boltzmann.",
            compare = References.football, accent = Color(0xFFFF9FC0),
        ),
        Entity(
            id = "matrioshka", name = "Matrioshka brain", kind = "Stellar computer",
            certainty = Certainty.Speculative, look = Look.Matrioshka,
            diameterM = 1.2e13,
            size = "Perhaps as wide as a solar system", mass = "Most of a planetary system, rebuilt", distance = "None known",
            hook = "A star wrapped in shell after shell of computers.",
            humanTerms = listOf(
                "Each shell would run on the waste heat of the one inside it.",
                "The outermost shell would be barely warm, glowing only in infrared.",
                "It would be close to the most powerful computer physics allows around a single star.",
            ),
            ifYouWereThere = "From outside you'd see no star at all: just a dim red globe, warm to infrared eyes.",
            howWeKnow = "Imagined by Robert Bradbury in the late 1990s, building on Freeman Dyson's 1960 idea. Infrared surveys have looked for structures like this and found nothing definite.",
            compare = References.neptuneOrbit, accent = Color(0xFFFF8A55),
        ),
        Entity(
            id = "warp", name = "Warp bubble", kind = "Faster-than-light spacetime",
            certainty = Certainty.Speculative, look = Look.WarpBubble,
            diameterM = 100.0,
            size = "Big enough for a ship", mass = "Needs exotic negative energy", distance = "Nowhere yet",
            hook = "Not moving through space, but moving space itself.",
            humanTerms = listOf(
                "Space shrinks ahead of the ship and stretches out behind it, carrying the bubble along.",
                "Inside, the ship floats in calm, flat space and feels no acceleration.",
                "Relativity limits things moving through space, not space itself, which once expanded faster than light.",
            ),
            ifYouWereThere = "You'd feel nothing. Ahead, the stars would crowd together and turn blue; behind, they'd thin out and redden.",
            howWeKnow = "Described by Miguel Alcubierre in 1994 as a solution to Einstein's equations. It needs huge amounts of negative energy, which may be impossible to gather.",
            compare = References.eiffel, accent = Color(0xFF8FC8FF),
        ),
    )

    fun byId(id: String) = all.first { it.id == id }
}
