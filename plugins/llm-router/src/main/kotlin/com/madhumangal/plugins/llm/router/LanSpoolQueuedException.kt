package com.madhumangal.plugins.llm.router

/**
 * Returned when a privacy-constrained or offline LLM request could not be completed
 * immediately and has been durably spooled to the PendingLlmJob Room outbox.
 */
class LanSpoolQueuedException(
    val jobId: String,
    message: String = "LLM request spooled to outbox ($jobId)"
) : Exception(message)
