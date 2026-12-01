package com.example.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Le miroir est le seul endroit de ce changement où une erreur serait **silencieuse** : rien ne
 * planterait, rien n'apparaîtrait dans un journal, et le curseur partirait simplement du mauvais
 * côté. Ces tests fixent la règle plutôt que de la laisser dans un commentaire.
 *
 * Ce qu'ils ne font pas, et qu'il faut dire : ils ne vérifient pas la matrice Android, qui ne
 * s'exécute pas sur JVM. Ils vérifient la règle dont la matrice dépend.
 */
class CameraFacingTest {

    /**
     * La caméra frontale regarde l'utilisateur : dans l'image brute, sa main droite apparaît à
     * gauche, comme sur une photo de quelqu'un qui vous fait face. Sans miroir, déplacer la main
     * vers sa droite ferait aller le curseur vers la gauche.
     */
    @Test
    fun `la camera avant est mise en miroir`() {
        assertTrue(CameraFacing.FRONT.mirrored)
    }

    /**
     * La caméra arrière regarde dans la **même direction** que l'utilisateur : son image est déjà
     * orientée comme ce qu'il voit. Un miroir y introduirait exactement l'inversion qu'il corrige
     * de l'autre côté.
     */
    @Test
    fun `la camera arriere n est pas mise en miroir`() {
        assertFalse(CameraFacing.REAR.mirrored)
    }

    /** Les deux conventions doivent différer, sans quoi l'une des deux est fausse. */
    @Test
    fun `les deux cameras ont des conventions opposees`() {
        assertEquals(1, CameraFacing.entries.count { it.mirrored })
        assertEquals(1, CameraFacing.entries.count { !it.mirrored })
    }

    /**
     * Le défaut reste la caméra avant, et c'est délibéré : les contraintes de l'arrière sont
     * physiques — distance minimale de mise au point, face de la main vue, appareil à tenir — et
     * dépendent de l'appareil. Faire d'une configuration non vérifiée le comportement par défaut
     * livrerait une panne par défaut sur les appareils où elle ne marche pas.
     */
    @Test
    fun `le defaut reste la camera avant`() {
        assertEquals(CameraFacing.FRONT, CameraFacing.DEFAULT)
    }

    @Test
    fun `les identifiants enregistres sont stables`() {
        assertEquals(CameraFacing.FRONT, CameraFacing.fromId("front"))
        assertEquals(CameraFacing.REAR, CameraFacing.fromId("rear"))
        assertEquals(CameraFacing.DEFAULT, CameraFacing.fromId("n'existe pas"))
        assertEquals(CameraFacing.DEFAULT, CameraFacing.fromId(null))
        // Les identifiants sont écrits dans les préférences : les renommer invaliderait les
        // réglages déjà enregistrés sur les appareils.
        assertEquals(listOf("front", "rear"), CameraFacing.entries.map { it.id })
    }
}
