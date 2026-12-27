package com.nyxel.yousufos.nest

import org.json.JSONObject

class Cinema(private val a: App) { val on = false; val title = ""; fun progress(x: JSONObject) {}; fun over(x: JSONObject) {}; fun heard(name: String, json: String) {}; fun open(x: JSONObject) {}; fun close() {}; fun enter() {}; fun key(k: Int) = false; fun back() = false }
class Jam(private val a: App) { fun stop() {} }
