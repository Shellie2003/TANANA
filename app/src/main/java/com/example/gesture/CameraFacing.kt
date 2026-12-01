package com.example.gesture

/**
 * Quelle caméra capte la main.
 *
 * ## Ce que la caméra arrière change, et pourquoi c'est plus qu'un réglage
 *
 * Le défaut de la caméra frontale n'est pas dans la mesure : c'est que **la main se trouve entre
 * l'œil et l'écran**. On masque précisément ce qu'on pilote. Aucun filtrage, aucun seuil et aucun
 * geste ne corrige cela, et c'est resté le défaut non traité de toute l'approche.
 *
 * La caméra arrière le supprime entièrement. La main passe derrière l'appareil, l'écran reste
 * dégagé, et le geste se rapproche de ce que fait une main droite qui se sert d'un téléphone. S'y
 * ajoute un avantage matériel : sur tout téléphone, le capteur arrière est meilleur que l'avant —
 * plus de pixels, meilleure optique, mise au point automatique — et la qualité des points de repère
 * en dépend directement.
 *
 * ## Les trois inconnues, qui sont physiques et non logicielles
 *
 * Elles ne se mesurent pas ici, et je ne vais pas prétendre le contraire. Ce réglage existe pour
 * qu'un appareil réel y réponde en quelques secondes.
 *
 *  1. **La distance minimale de mise au point.** L'objectif principal arrière d'un téléphone ne
 *     fait généralement pas le point en dessous de 10 à 20 cm. Une main juste derrière l'appareil,
 *     « comme si elle touchait l'écran », serait donc floue, et des points de repère flous ne valent
 *     rien. La main devra probablement se tenir à 20-30 cm, ce qui reste plus reposant que tendue
 *     devant l'écran.
 *  2. **Quelle face de la main est vue.** Paume vers l'écran, la caméra voit le **dos** de la main,
 *     que le modèle gère moins bien que la paume. Doigts pointés vers l'objectif, la main est vue
 *     en raccourci, et c'est le pire cas pour l'estimation.
 *  3. **L'appareil doit être tenu ou posé** par l'autre main. Deux mains sont donc occupées, comme
 *     pour un usage tactile ordinaire : le gain n'est franc que si le téléphone est posé sur un
 *     support, ou si toucher l'écran n'est pas une option.
 *
 * ## Le miroir, et pourquoi il dépend de la caméra
 *
 * C'est le seul endroit où une erreur serait **silencieuse**, donc le seul qui mérite d'être écrit
 * en détail.
 *
 * La caméra frontale regarde l'utilisateur : dans l'image brute, sa main droite apparaît à gauche,
 * comme sur une photo de quelqu'un qui vous fait face. Déplacer la main vers sa droite ferait donc
 * aller le curseur vers la gauche. Le miroir rétablit la correspondance, et c'est pour cela qu'il
 * existe.
 *
 * La caméra arrière regarde dans la **même direction que l'utilisateur**. Son image est donc déjà
 * orientée comme ce qu'il voit : la droite de l'image est sa droite. Un miroir y introduirait
 * exactement l'inversion qu'il corrige de l'autre côté.
 *
 * Le miroir n'a en revanche aucun effet sur la latéralité telle que l'application l'utilise, parce
 * qu'elle ne l'utilise pas : l'étiquette main gauche / main droite de MediaPipe n'est lue nulle
 * part, et le modèle de points de repère est entraîné sur les deux mains dans toutes les
 * orientations. Une remarque du code l'affirmait, et la vérification l'a démentie — c'est bien la
 * convention de coordonnées qui est en jeu, pas le suivi.
 */
enum class CameraFacing(
    val id: String,
    val label: String,
    val description: String,
    /**
     * L'image doit-elle être mise en miroir ?
     *
     * Vrai si et seulement si la caméra regarde l'utilisateur. Voir l'explication de la classe.
     */
    val mirrored: Boolean
) {
    FRONT(
        "front", "Avant",
        "La main se tient devant l'écran. Elle masque alors une partie de ce qu'elle pilote.",
        mirrored = true
    ),

    REAR(
        "rear", "Arrière",
        "La main passe derrière l'appareil : l'écran reste dégagé, et le capteur est meilleur. " +
            "Le téléphone doit être tenu de l'autre main ou posé, et la main assez loin pour " +
            "que l'objectif fasse le point.",
        mirrored = false
    );

    companion object {
        /**
         * La caméra avant reste le défaut, et ce n'est pas un désaveu de l'arrière.
         *
         * Les trois inconnues ci-dessus sont physiques et dépendent de l'appareil : si l'objectif
         * ne fait pas le point à la distance où la main se tient, l'application paraît simplement
         * morte. Faire d'une configuration que je ne peux pas vérifier le comportement par défaut
         * reviendrait à livrer une panne par défaut. Le changement est à un appui dans les
         * réglages, et le défaut suivra ce que l'appareil aura dit.
         */
        val DEFAULT = FRONT

        fun fromId(id: String?): CameraFacing = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}
