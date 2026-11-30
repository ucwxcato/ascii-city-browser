package com.asciicity.web

import org.khronos.webgl.ArrayBuffer
import kotlin.js.Promise

// Hand-written subset of the Web Audio API. Names carry a Web prefix so they do not clash with
// stdlib declarations; @JsName maps each back to the browser global.

@JsName("AudioContext")
external class WebAudioContext {
    val currentTime: Double
    val destination: WebAudioNode
    val state: String

    fun createGain(): WebGainNode
    fun createBufferSource(): WebBufferSourceNode
    fun createStereoPanner(): WebStereoPannerNode
    fun decodeAudioData(data: ArrayBuffer): Promise<WebAudioBuffer>
    fun resume(): Promise<Unit>
    fun suspend(): Promise<Unit>
}

external interface WebAudioNode {
    fun connect(destination: WebAudioNode): WebAudioNode
}

external interface WebAudioParam {
    var value: Double
    fun setTargetAtTime(target: Double, startTime: Double, timeConstant: Double)
}

external interface WebGainNode : WebAudioNode {
    val gain: WebAudioParam
}

external interface WebStereoPannerNode : WebAudioNode {
    val pan: WebAudioParam
}

external interface WebBufferSourceNode : WebAudioNode {
    var buffer: WebAudioBuffer?
    var loop: Boolean
    val playbackRate: WebAudioParam
    fun start()
}

external interface WebAudioBuffer
