package com.permitrack.app.model

/**
 * Tipos puros do domínio, sem dependência de Android/Room, para que o núcleo
 * lógico (classificação, detecção de mudanças, relatório e busca) possa ser
 * compilado e testado na JVM comum, fora do Android SDK.
 *
 * A ordem de declaração é a ordem de severidade: [LOW] < [MEDIUM] < [HIGH] <
 * [CRITICAL]. Ordenar por `risk.ordinal` é a forma correta de ordenar por
 * risco; ordenar pelo nome em texto produz CRITICAL < HIGH < LOW < MEDIUM,
 * que foi o bug da consulta SQL na versão 0.2.0.
 */
enum class RiskLevel { LOW, MEDIUM, HIGH, CRITICAL }

data class PermissionSnapshot(
    val name: String,
    val group: String?,
    val protection: String,
    val risk: RiskLevel,
    val explanation: String,
    val potentiallyExcessive: Boolean
)
