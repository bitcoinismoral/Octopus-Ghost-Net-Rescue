package io.github.bitcoinismoral.octopusrescue

import kotlin.random.Random

enum class FactKind(val label: String) {
    OCTOPUS("OCTOPUS FACT"),
    MIND("OCTOPUS MINDS"),
    GHOST_GEAR("GHOST NET FACT")
}

class Fact(val kind: FactKind, val text: String)

/**
 * Facts shown when an octopus is rescued. Sources for each fact are listed in FACTS.md
 * at the root of the repository. Please add a source there when adding a fact here.
 */
object Facts {
    val octopus = listOf(
        "Octopuses have three hearts: two pump blood through the gills, and one pumps it around the rest of the body.",
        "Octopus blood is blue. It carries oxygen with a copper-based protein called hemocyanin instead of iron-based hemoglobin.",
        "A common octopus has roughly 500 million neurons, and about two-thirds of them are in its arms rather than its brain.",
        "Octopus suckers are covered in chemical receptors, so an octopus can taste whatever it touches.",
        "Octopuses can change the color and texture of their skin in a fraction of a second, using thousands of color cells called chromatophores.",
        "Octopuses are thought to be colorblind, yet they still blend into their surroundings with astonishing accuracy.",
        "An octopus has no bones. Its only hard part is its beak, so it can squeeze through almost any gap bigger than that.",
        "Veined octopuses carry coconut-shell halves around and assemble them into a shelter: one of the first known cases of tool use by an invertebrate.",
        "In aquariums, octopuses have learned to unscrew jar lids to reach food inside, and some can even open a jar from the inside.",
        "In one aquarium study, giant Pacific octopuses reacted differently to two people dressed alike, suggesting they can recognize individual humans.",
        "The mimic octopus can impersonate dangerous animals such as lionfish and sea snakes to scare off predators.",
        "When threatened, an octopus can squirt a cloud of ink to confuse a predator while it jets away.",
        "Octopuses swim by jet propulsion, forcing water out through a tube called a siphon.",
        "An octopus can regrow a lost arm.",
        "Most octopus species live only one to two years.",
        "A deep-sea octopus was filmed guarding her eggs for about 53 months, the longest egg-brooding period known for any animal.",
        "Mother octopuses usually stop eating while they guard their eggs, and die soon after the eggs hatch.",
        "Octopuses sometimes hunt alongside fish, and have been filmed 'punching' fish partners that try to grab the prey.",
        "In experiments, some octopuses repeatedly pushed floating objects into a water current and let them drift back, behavior scientists describe as play.",
        "Octopus pupils are horizontal slits, and the octopus keeps them level with the horizon even when its body tilts.",
        "Octopus arms can act partly on their own: each arm has its own cluster of neurons that controls much of its movement.",
        "In 2022 the United Kingdom legally recognized octopuses as sentient beings that can feel pain.",
        "Octopuses have two sleep stages. In 'active sleep' their skin flashes through color patterns, which some scientists compare to dreaming.",
        "The plural of octopus is 'octopuses' (or 'octopodes'). The word is Greek, so the Latin-style 'octopi' isn't really correct.",
        "Octopuses are famous escape artists. Aquarium octopuses have climbed out of tanks and slipped down drainpipes.",
        "Many octopuses pile up stones and shells at the entrance of their den, like a door they can pull shut.",
        "The giant Pacific octopus is the largest known octopus species; big ones can measure more than 4 meters from arm tip to arm tip.",
        "Octopuses can feel low-frequency vibrations in the water, so they can sense things like approaching boat engines."
    )

    /** Octopus intelligence, sentience, and why they matter for their own sake. */
    val mind = listOf(
        "Octopus intelligence evolved completely separately from ours. Our last common ancestor was a tiny worm-like animal more than 500 million years ago.",
        "Philosopher Peter Godfrey-Smith has written that meeting an octopus is probably the closest we will come to meeting an intelligent alien.",
        "In a 2021 study, octopuses avoided a place where they had felt pain and preferred a place where they got pain relief: strong evidence that pain feels bad to them, not just a reflex.",
        "In 2024, dozens of leading scientists and philosophers signed the New York Declaration on Animal Consciousness, saying there's at least a realistic possibility that octopuses have conscious experiences.",
        "The New York Declaration says that when an animal may be conscious, it's irresponsible to ignore that possibility in decisions that affect it.",
        "A 2021 scientific review for the UK government found strong evidence that octopuses and other cephalopods are sentient: they can feel pain and pleasure.",
        "Many philosophers argue that a being who can feel pain and joy matters for its own sake, not just for what it's useful for. By that standard, every octopus counts.",
        "Individual octopuses have distinct personalities: some are bold, some shy, some curious. Each one you free is a someone, not a something.",
        "Octopuses live solitary lives and get no lessons from their parents, yet they solve puzzles, use tools and learn mazes within their short lives.",
        "Octopuses can learn to tell apart shapes, patterns and even individual people, and they remember what they've learned.",
        "Aquarium keepers have reported octopuses squirting water at lights that bothered them, and at particular people they seemed to dislike.",
        "Since 2010, European Union law has protected cephalopods like octopuses used in scientific research, the only invertebrates covered.",
        "In 2024 Washington State became the first place in the world to ban octopus farming, and California banned it later that year.",
        "Octopuses explore new objects with obvious curiosity, often investigating things that have nothing to do with food.",
        "Learning about minds so different from ours helps us understand what minds and consciousness are, one reason scientists call octopuses uniquely important.",
        "Valuing octopuses isn't about how useful they are to us. A creature that can experience its own life has a life that matters to it.",
        "Octopuses show how intelligence can be spread through a body: most of their neurons are in their arms, which can taste, touch and decide."
    )

    val ghostGear = listOf(
        "'Ghost gear' is fishing gear that has been lost or abandoned at sea. It can keep catching and killing animals for decades.",
        "Researchers estimate that about 2% of all fishing gear used worldwide ends up lost in the ocean every year.",
        "Nearly 4% of bottom trawl nets are lost to the sea every year, according to a global survey of fishers.",
        "About 740,000 km of fishing line is lost in the oceans each year: enough to wrap around the Earth about 18 times.",
        "An estimated 14 billion longline fishing hooks are lost at sea every year.",
        "More than 25 million fishing pots and traps are lost each year. Octopuses, crabs and fish can get trapped inside these 'ghost traps'.",
        "Scientists estimated that at current loss rates, in about 65 years there would be enough lost fishing net in the sea to cover the whole planet.",
        "At least 46% of the floating plastic in the Great Pacific Garbage Patch, by weight, is fishing nets.",
        "Most modern fishing nets are made of plastic such as nylon. They don't rot away; they break into smaller and smaller pieces of microplastic.",
        "Hundreds of thousands of animals are estimated to die each year after being caught in fishing nets they were never meant to catch.",
        "When an animal gets stuck in a ghost net, it can attract predators that then get trapped too, so the net keeps killing in a cycle.",
        "Ghost nets snag on coral reefs. As currents drag them back and forth, they break coral and smother it.",
        "Sea turtles, seals, dolphins, whales and seabirds are all regularly found tangled in lost fishing nets.",
        "Bottom trawling drags heavy nets across the seafloor, damaging the habitats where octopuses live and hunt.",
        "Most fishing gear is not lost on purpose: storms, snags on the seafloor and tangles with other gear are common causes.",
        "Smaller fishing boats tend to lose more gear than large ones, so solutions need to work for small-scale fishers too.",
        "Volunteer divers around the world remove ghost nets by hand, cutting them free piece by piece and floating them up with lift bags.",
        "Recovered fishing nets can be recycled into nylon that's used to make clothing, carpets and skateboards.",
        "International guidelines encourage marking fishing gear so lost nets can be traced back to their owners and recovered.",
        "Lost nets can drift with ocean currents for thousands of kilometers before washing up on reefs and beaches far from where they were lost."
    )
}

/**
 * Deals facts in a shuffled order without repeats, cycling through octopus-minds facts,
 * ghost-gear facts and general octopus facts.
 */
class FactDeck(seed: Int = 0) {
    private val rng = Random(seed + 12345)
    private val piles = HashMap<FactKind, ArrayList<String>>()
    private val order = listOf(FactKind.MIND, FactKind.GHOST_GEAR, FactKind.OCTOPUS)
    private var index = 0

    fun next(): Fact {
        val kind = order[index % order.size]
        index++
        val pile = piles.getOrPut(kind) { ArrayList() }
        if (pile.isEmpty()) {
            pile.addAll(
                when (kind) {
                    FactKind.OCTOPUS -> Facts.octopus
                    FactKind.MIND -> Facts.mind
                    FactKind.GHOST_GEAR -> Facts.ghostGear
                }
            )
            pile.shuffle(rng)
        }
        return Fact(kind, pile.removeAt(pile.size - 1))
    }
}
