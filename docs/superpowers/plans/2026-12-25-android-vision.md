# Android Control 0.6.0 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Mila na polecenie wyszukuje informacje w aplikacjach Androida bez własnego API, informuje o wyniku i oddaje kontrolę.

**Architecture:** Istniejący NavService, panel STOP i rozmowa. Podpisana Pracownia zachowuje stary kontrakt. Osobna zgoda otwiera dozwolone aplikacje. Model proponuje jedną operację na podstawie bieżącego drzewa lub zdjęcia okna. Telefon sprawdza dowód i ograniczenia.

**Tech Stack:** Kotlin i Android Views, API 36, obraz okna od API 34, Cloud Run Node, Scribe i Qwen.
**Spec:** [Dyrektywa](../specs/2026-12-25-accessos-master-2.md) i zakres 0.6.0 z 25 grudnia. Tylko sterowanie i wzrok. Bez nowych integracji, zmian głosu i benchmarków.

## Global Constraints
Bez PC i ADB w produkcie. Żadnych kont, płatności, tajemnic i chronionych okien. Wygaszenie ekranu i STOP unieważniają operacje. Poprzedni punkt refs/accessos/base060, rewizja mila-00013-x42. Bez zmiany limitów finansowych.

## Review Focus
Zmiana okna w czasie analizy, zdezaktualizowane położenie, identyczne etykiety, anulowanie, brak dowodu skutku.

## Kroki
- [x] Agent 1. Test nieaktualnych pikseli i prostokątów. Vision60.kt, zdjęcie okna, tekst i indeks zgodny z ARTEMIS. Sprawdzić odmowę.
- [x] Agent 2. Test uprawnień, węzłów i gestów. Hands60.kt, przejścia, świeżość i kontrola wykonania przez NavService.
- [x] Agent 3. Test zapętleń i niewystarczającego dowodu. Runtime60.kt, historia, limity, wycofanie i ponowna obserwacja.
- [x] Lead. Contract60.kt, MilaClient, Control60, IntegrationHub50 i backend42. Test błędnej odpowiedzi, powtórki i limitu przed wdrożeniem. Spiąć wybór aplikacji, decyzje i mowę.
- [x] Recenzja, node --test backend42/*.test.mjs i gradlew.bat :app:testDebugUnitTest. Próby na 5576 w ramach zgody, sprawdzenie STOP, zwrotu i odczytu obrazu, wyłączenie dostępu, dokumentacja ograniczeń.

## Odbiór prywatnego pilota

Zrealizowano kroki wykonawcze. Stan kryteriów produktu oraz ścieżki bez potwierdzenia opisuje [raport](../../../dowody/0.6.0/README.md). [ADR 0020](../../adr/0020-sterowanie-obraz.md) dokumentuje zależności.

Uzupełnienia po próbach i recenzji obejmują rozdzielenie obserwacji i wykonania, skracanie historii, oczekiwanie na przejściowy panel, kontrolę powtórnego pobrania obrazu i oddzielenie odpowiedzi wizualnej od wskazania miejsca. Test na Samsungu, samodzielny odczyt wyłącznie graficznego napisu oraz potwierdzenie gestu dobranego z obrazu w obcej aplikacji pozostają otwarte.
