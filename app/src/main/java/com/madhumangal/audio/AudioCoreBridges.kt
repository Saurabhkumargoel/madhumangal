package com.madhumangal.audio

/**
 * Compatibility bridges mapping legacy `com.madhumangal.audio.*` symbols
 * to their canonical `:core:audio` implementations in `com.madhumangal.core.audio`.
 */
typealias AudioBufferManager = com.madhumangal.core.audio.AudioBufferManager
typealias PcmResampler = com.madhumangal.core.audio.PcmResampler
typealias DualBusAudioSplitter = com.madhumangal.core.audio.DualBusAudioSplitter
typealias DualBusFrame = com.madhumangal.core.audio.DualBusFrame
typealias WavFileWriter = com.madhumangal.core.audio.WavFileWriter
typealias AudioRecordingState = com.madhumangal.core.audio.AudioRecordingState
typealias VadFrameTracker = com.madhumangal.core.audio.VadFrameTracker
