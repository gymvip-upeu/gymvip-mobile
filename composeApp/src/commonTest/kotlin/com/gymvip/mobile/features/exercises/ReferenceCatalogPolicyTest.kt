package com.gymvip.mobile.features.exercises

import kotlin.test.*

class ReferenceCatalogPolicyTest {
    private val reference = ExerciseCatalogItem("reference:0001", "Guía", "Guide", "Piernas", "Piernas", "Piernas", "Barra", "Piernas",
        imagePath="https://example.test/image.jpg",gifPath="https://example.test/video.gif")
    @Test fun noLicenseNeverLoadsReferenceMediaButKeepsInstructions(){
        val text=referenceMediaPolicy(reference.copy(steps=listOf("Instrucción")),false)
        assertEquals("",text.imagePath);assertEquals("",text.gifPath);assertEquals(listOf("Instrucción"),text.steps)
        assertEquals(reference,referenceMediaPolicy(reference,true))
    }
    @Test fun publishedGymMediaRemainsIndependentFromReferenceLicense(){
        val gym=reference.copy(id="published-id")
        assertEquals(gym,referenceMediaPolicy(gym,false))
    }
    @Test fun generalReferencesNeverReplacePublishedRoutineIdentity(){
        val published=reference.copy(id="server-id",nameEs="Sentadilla")
        val guide=reference.copy(nameEs="Sentadilla")
        assertEquals(published,findRoutineExercise(listOf(guide,published),"server-id","Sentadilla"))
    }
}
