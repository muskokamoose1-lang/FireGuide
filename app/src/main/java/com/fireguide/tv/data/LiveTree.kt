package com.fireguide.tv.data

data class TreeNode(
    val id: String,
    val label: String,
    val children: List<TreeNode> = emptyList(),
)

/** The Live TV category structure. Channels are assigned to leaf nodes. */
object LiveTree {
    const val FAV = "fav"
    const val ALL = "all"
    const val HIDDEN = "hidden"
    const val EXCLUDED = "excluded"
    const val ADULT = "adult"

    val roots: List<TreeNode> = listOf(
        TreeNode(FAV, "Favorites"),
        TreeNode(ALL, "All Channels"),
        TreeNode(
            "us", "USA",
            listOf(
                TreeNode("us.locals", "Locals & Networks"),
                TreeNode(
                    "us.sports", "Sports",
                    listOf(
                        TreeNode("us.sports.mlb", "MLB"),
                        TreeNode("us.sports.nba", "NBA"),
                        TreeNode("us.sports.nhl", "NHL"),
                        TreeNode("us.sports.nfl", "NFL"),
                        TreeNode("us.sports.more", "More Sports"),
                    ),
                ),
                TreeNode("us.news", "News"),
                TreeNode("us.other", "Entertainment & More"),
            ),
        ),
        TreeNode(
            "ca", "Canada",
            listOf(
                TreeNode("ca.locals", "Locals & Networks"),
                TreeNode("ca.sports", "Sports (TSN, Sportsnet...)"),
                TreeNode("ca.other", "News & More"),
            ),
        ),
        TreeNode("movies", "Movie Channels (US, CA, UK)"),
        TreeNode(ADULT, "Adult (18+)"),
    )

    private val byId: Map<String, TreeNode> by lazy {
        val m = HashMap<String, TreeNode>()
        fun walk(n: TreeNode) { m[n.id] = n; n.children.forEach(::walk) }
        roots.forEach(::walk)
        m
    }

    private val pathLabels: Map<String, String> by lazy {
        val m = HashMap<String, String>()
        fun walk(n: TreeNode, prefix: String) {
            val p = if (prefix.isEmpty()) n.label else "$prefix > ${n.label}"
            m[n.id] = p
            n.children.forEach { walk(it, p) }
        }
        roots.forEach { walk(it, "") }
        m
    }

    fun node(id: String): TreeNode? = byId[id]

    fun path(id: String): String = when (id) {
        HIDDEN -> "Hidden"
        EXCLUDED -> "Not sorted into any category"
        else -> pathLabels[id] ?: id
    }

    /** The node itself plus every node below it. */
    fun withDescendants(id: String): Set<String> {
        val out = HashSet<String>()
        fun walk(n: TreeNode) { out.add(n.id); n.children.forEach(::walk) }
        byId[id]?.let(::walk)
        return out
    }

    /** Nodes a channel can be moved to (leaves of the tree, excluding Favorites/All). */
    val assignable: List<String> by lazy {
        val out = ArrayList<String>()
        fun walk(n: TreeNode) {
            if (n.id == FAV || n.id == ALL) return
            if (n.children.isEmpty()) out.add(n.id) else n.children.forEach(::walk)
        }
        roots.forEach(::walk)
        out
    }

    /** Display order used to sort channels inside "All" and parent nodes. */
    val order: Map<String, Int> by lazy { assignable.withIndex().associate { it.value to it.index } }
}
