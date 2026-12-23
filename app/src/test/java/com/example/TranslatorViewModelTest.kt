package com.example

import com.example.core.domain.model.ModelStatus
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDomain
import com.example.feature.translator.TranslatorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslatorViewModelTest {

    @Test
    fun `selecting same source language swaps target automatically`() {
        val vm = TranslatorViewModel()
        assertEquals(SupportedLanguage.ARABIC, vm.uiState.value.sourceLanguage)
        assertEquals(SupportedLanguage.TURKISH, vm.uiState.value.targetLanguage)

        vm.selectSourceLanguage(SupportedLanguage.TURKISH)
        assertEquals(SupportedLanguage.TURKISH, vm.uiState.value.sourceLanguage)
        assertEquals(SupportedLanguage.ARABIC, vm.uiState.value.targetLanguage)
    }

    @Test
    fun `swapLanguages reverses pair and preserves non-blank input`() {
        val vm = TranslatorViewModel()
        vm.updateInputText("مرحبا بالعالم")
        vm.swapLanguages()

        assertEquals(SupportedLanguage.TURKISH, vm.uiState.value.sourceLanguage)
        assertEquals(SupportedLanguage.ARABIC, vm.uiState.value.targetLanguage)
        assertEquals("مرحبا بالعالم", vm.uiState.value.inputText)
        assertEquals(2, vm.uiState.value.wordCount)
    }

    @Test
    fun `translate request stays honest with NotBundled model status`() {
        val vm = TranslatorViewModel()
        vm.updateInputText("Test input sentence")
        vm.onTranslateRequested()

        assertEquals(ModelStatus.NotBundled, vm.uiState.value.modelStatus)
        assertTrue(vm.uiState.value.hasAttemptedTranslate)
        assertTrue(vm.uiState.value.outputText.isEmpty())
    }

    @Test
    fun `applyQuickPreset sets pair and domain cleanly`() {
        val vm = TranslatorViewModel()
        vm.applyQuickPreset(
            source = SupportedLanguage.ENGLISH,
            target = SupportedLanguage.ARABIC,
            domain = TranslationDomain.NEWS
        )
        assertEquals(SupportedLanguage.ENGLISH, vm.uiState.value.sourceLanguage)
        assertEquals(SupportedLanguage.ARABIC, vm.uiState.value.targetLanguage)
        assertEquals(TranslationDomain.NEWS, vm.uiState.value.domain)
        assertFalse(vm.uiState.value.hasAttemptedTranslate)
    }
}
