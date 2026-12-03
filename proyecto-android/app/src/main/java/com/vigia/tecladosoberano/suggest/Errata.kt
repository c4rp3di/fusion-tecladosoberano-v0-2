package com.vigia.tecladosoberano.suggest

/**
 * Detecta palabras que probablemente son una errata de dedo de otra del diccionario:
 * una letra cambiada por una tecla vecina (x↔c, j↔u…), dos letras cambiadas de sitio,
 * una letra de más o una que falta. Sirve para no aprenderlas y para marcarlas al limpiar.
 */
object Errata {

    private const val LETRAS = "abcdefghijklmnopqrstuvwxyzñ"

    /** Teclas vecinas en un QWERTY español (misma fila o filas contiguas, con el desfase real de las filas). */
    private val VECINAS: Map<Char, String> = run {
        val filas = listOf("qwertyuiop", "asdfghjklñ", "zxcvbnm")
        val desfase = floatArrayOf(0f, 0.25f, 0.75f)
        class T(val c: Char, val x: Float, val y: Int)
        val teclas = ArrayList<T>()
        filas.forEachIndexed { r, fila -> fila.forEachIndexed { i, c -> teclas.add(T(c, i + desfase[r], r)) } }
        teclas.associate { a ->
            a.c to teclas.filter { b ->
                b !== a && kotlin.math.abs(a.y - b.y) <= 1 && kotlin.math.abs(a.x - b.x) <= 1.1f
            }.map { it.c }.joinToString("")
        }
    }

    fun sospechosa(dic: Dictionary, palabra: String): Boolean {
        val n = Dictionary.normalizar(palabra)
        if (n.length < 3 || dic.contiene(n)) return false

        // Una letra cambiada por una tecla vecina.
        for (i in n.indices) {
            val vecinas = VECINAS[n[i]] ?: continue
            for (v in vecinas) {
                if (dic.contiene(n.substring(0, i) + v + n.substring(i + 1))) return true
            }
        }
        // Dos letras seguidas cambiadas de sitio.
        for (i in 0 until n.length - 1) {
            if (n[i] == n[i + 1]) continue
            val c = n.substring(0, i) + n[i + 1] + n[i] + n.substring(i + 2)
            if (dic.contiene(c)) return true
        }
        // Una letra de más.
        for (i in n.indices) {
            val c = n.removeRange(i, i + 1)
            if (c.length >= 3 && dic.contiene(c)) return true
        }
        // Una letra que falta.
        for (i in 0..n.length) {
            for (l in LETRAS) {
                if (dic.contiene(n.substring(0, i) + l + n.substring(i))) return true
            }
        }
        return false
    }

    /** Teclas que quedan pegadas a la barra espaciadora: se pulsan por error en lugar del espacio. */
    private const val POR_ESPACIO = "nbvm"

    /**
     * Palabras del diccionario a una errata de dedo de [palabra], de más a menos probable:
     * tecla vecina, letras cambiadas de sitio, letra que falta y letra de más (dentro de cada grupo, por frecuencia).
     * Incluye errores en la primera letra (xasa -> casa).
     */
    fun candidatas(dic: Dictionary, palabra: String): List<String> {
        val n = Dictionary.normalizar(palabra)
        if (n.length < 2 || dic.contiene(n)) return emptyList()
        if (n.length == 2) {
            // Palabras de 2 letras («sk» -> «si»): solo tecla vecina y solo si el resultado es de las más comunes.
            val cortas = ArrayList<Int>()
            for (i in n.indices) {
                val vecinas = VECINAS[n[i]] ?: continue
                for (v in vecinas) {
                    val idx = dic.buscar(n.substring(0, i) + v + n.substring(i + 1))
                    if (idx in 0..149 && idx !in cortas) cortas.add(idx)
                }
            }
            return cortas.sorted().map { dic.words[it] }
        }
        val grupos = List(4) { ArrayList<Int>() }
        val vistos = HashSet<Int>()
        fun probar(g: Int, c: String) {
            if (c.length < 3) return
            val idx = dic.buscar(c)
            if (idx >= 0 && vistos.add(idx)) grupos[g].add(idx)
        }
        for (i in n.indices) {
            val vecinas = VECINAS[n[i]] ?: continue
            for (v in vecinas) probar(0, n.substring(0, i) + v + n.substring(i + 1))
        }
        for (i in 0 until n.length - 1) {
            if (n[i] != n[i + 1]) probar(1, n.substring(0, i) + n[i + 1] + n[i] + n.substring(i + 2))
        }
        for (i in 0..n.length) {
            for (l in LETRAS) probar(2, n.substring(0, i) + l + n.substring(i))
        }
        for (i in n.indices) probar(3, n.removeRange(i, i + 1))
        return grupos.flatMap { g -> g.sorted().map { dic.words[it] } }
    }

    /**
     * Dos palabras pegadas por una tecla de al lado del espacio («holanmundo» -> «hola mundo»):
     * se cambia n, b, v o m por un espacio si las dos mitades (de 2+ letras) son palabras del diccionario.
     * Solo si lo escrito entero no es una palabra. Devuelve el texto con el espacio, o null.
     */
    fun separar(dic: Dictionary, palabra: String): String? {
        val n = Dictionary.normalizar(palabra)
        if (n.length < 5 || dic.contiene(n)) return null
        var mejor: String? = null
        var mejorPuntos = Int.MAX_VALUE
        for (i in 2..n.length - 3) {
            if (n[i] !in POR_ESPACIO) continue
            val il = dic.buscar(n.substring(0, i))
            val ir = dic.buscar(n.substring(i + 1))
            if (il < 0 || ir < 0) continue
            val puntos = il + ir
            if (puntos < mejorPuntos) {
                mejorPuntos = puntos
                mejor = dic.words[il] + " " + dic.words[ir]
            }
        }
        return mejor
    }
}
