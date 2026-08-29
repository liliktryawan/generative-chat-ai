package com.my.aiassist

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform