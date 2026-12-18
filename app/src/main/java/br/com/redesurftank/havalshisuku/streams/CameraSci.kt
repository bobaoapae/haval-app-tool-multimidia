package br.com.redesurftank.havalshisuku.streams

/**
 * SCI (Self-Calibrated Illumination, Ma et al., CVPR 2022: github.com/vis-opt-group/SCI, MIT), the
 * "easy" weights' illumination network, run in GlFanout's shaders after the de-bloom ([CameraVeil]).
 *
 * At inference SCI is three 3x3 convolutions on RGB: f1 = relu(conv1(x)); f2 = f1 + relu(bn(conv2(f1)));
 * illum = clamp(sigmoid(conv3(f2)) + x, 1e-4, 1); out = x / illum. Batch norm is folded into conv2
 * here. GlFanout runs conv1 into an offscreen texture once per camera frame ([F1_SCALE] packs f1
 * into 8 bits: < 2/255 off on the owner's night frames) and conv2 + conv3 in the picture's own
 * shader; the result is used as a luma gain only, so colour stays (alone SCI shifts it).
 * Weights: CVPR/weights/easy.pt, extracted 2026-12-11. Weight layout [out][in][ky][kx], PyTorch
 * cross-correlation (ky = 0 is the row above).
 *
 * The weights come from SCI, under its license:
 *
 * MIT License
 *
 * Copyright (c) 2022 Tengyu Ma
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
object CameraSci {
    const val F1_SCALE = 2.5f
    /** W1: shape [3, 3, 3, 3], row-major. */
    val W1 = floatArrayOf(0.0242090f, -0.0051139f, 0.0003149f, -0.0201253f, 0.0463955f, 0.0050097f, 0.0272263f, -0.0131097f, -0.0120998f, 0.0151202f, 0.0222457f, -0.0073407f, -0.0012680f, 0.0645955f, -0.0087901f, -0.0036336f, 0.0162916f, -0.0126217f, -0.0387697f, 0.0142548f, 0.0117395f, 0.0382070f, 0.0519387f, 0.0351691f, 0.0379160f, 0.0087925f, -0.0367890f, -0.0072963f, -0.0228320f, 0.0277419f, 0.0173663f, 0.0687494f, -0.0553302f, 0.0026003f, -0.0177318f, 0.0117131f, -0.0281321f, -0.0192252f, 0.0105781f, 0.0173563f, 0.1015301f, -0.0507256f, 0.0017229f, -0.0098432f, 0.0082405f, -0.0089574f, -0.0275961f, -0.0154635f, 0.0218509f, 0.1070686f, -0.0244323f, 0.0082591f, 0.0406892f, 0.0305878f, 0.0293664f, -0.0032668f, 0.0143161f, -0.0291625f, -0.0734377f, -0.0127485f, 0.0226116f, -0.0636228f, 0.0195774f, 0.0212260f, 0.0284975f, 0.0023371f, -0.0182509f, -0.0746151f, 0.0003200f, 0.0086003f, -0.0133129f, 0.0022999f, -0.0127620f, 0.0245580f, -0.0171645f, 0.0404129f, 0.0316101f, 0.0496089f, 0.0151093f, 0.0500299f, 0.0516947f)
    /** B1: shape [3], row-major. */
    val B1 = floatArrayOf(0.0337621f, 0.0268887f, 0.0341145f)
    /** W2: shape [3, 3, 3, 3], row-major. */
    val W2 = floatArrayOf(-12.4662371f, -6.9076505f, -3.0144320f, -1.9205021f, 2.4752808f, 10.2879887f, 1.8352289f, 2.8118336f, 3.8373587f, 16.0794945f, -16.8306293f, 0.7536332f, 6.2708511f, 6.3853297f, 16.1672211f, -0.6762572f, -14.8065186f, 4.3531485f, 18.8000927f, 28.3761997f, 6.4367700f, 12.4369059f, 16.4529819f, -15.4856510f, -5.1497803f, 10.6817732f, 4.9403410f, -2.6692221f, 7.4601245f, -1.7539665f, 3.8297827f, 9.0660448f, 9.8979969f, 2.7847946f, 5.8301735f, -2.0632334f, -9.2031193f, 9.5486069f, 1.5746274f, 1.1376798f, -0.8903400f, 11.6080256f, -5.9945321f, -0.2703125f, 0.3719216f, -5.3036547f, -10.2066936f, 4.3272800f, 1.9738108f, 10.7008200f, -6.4423227f, -0.7555708f, 5.0363245f, 3.3568265f, -0.4616268f, -5.8064499f, 2.4874814f, -1.3891569f, -3.8401468f, 2.8526256f, 3.1677072f, -3.3625185f, -4.5801716f, 9.9355631f, -12.5040264f, 1.1909195f, 6.4349365f, -16.9751625f, 2.5550430f, -0.4974804f, 14.2542143f, -3.7483878f, 10.6227074f, 12.2762718f, 0.7763515f, 8.2803183f, -9.4649754f, 3.8581560f, 0.7371528f, -5.6467524f, 1.2121900f)
    /** B2: shape [3], row-major. */
    val B2 = floatArrayOf(-0.7443548f, 0.9465351f, 2.6990156f)
    /** W3: shape [3, 3, 3, 3], row-major. */
    val W3 = floatArrayOf(-0.0682532f, 0.0624667f, -0.0089213f, -0.0532560f, 0.0099808f, 0.0126116f, 0.0196689f, 0.0916592f, 0.0496135f, -0.0325404f, -0.0178919f, -0.0171107f, -0.0737799f, -0.0453057f, -0.0551725f, -0.0247806f, -0.1142285f, -0.0837183f, 0.0933905f, -0.0578094f, 0.0021775f, -0.0207095f, 0.0853079f, 0.0431995f, 0.0143997f, 0.0763182f, 0.0418897f, -0.0517288f, 0.0248325f, -0.0058203f, -0.0623868f, -0.0242996f, -0.0039533f, 0.0055401f, 0.0857169f, 0.0299014f, -0.0249392f, -0.0252960f, -0.0092832f, -0.0761671f, -0.0514521f, -0.0334255f, -0.0012234f, -0.1055621f, -0.0372485f, 0.0725366f, -0.0169204f, 0.0022310f, 0.0033556f, 0.0875293f, 0.0246468f, 0.0016997f, 0.0817036f, 0.0085106f, -0.0412056f, -0.0268233f, -0.0026056f, -0.0800483f, -0.0718394f, -0.0342890f, -0.0063851f, 0.0641768f, -0.0060333f, 0.0043785f, -0.0561920f, 0.0045427f, -0.0663387f, -0.0911809f, 0.0210088f, 0.0137802f, -0.0808470f, 0.0492640f, 0.0911272f, 0.0132116f, 0.0183699f, 0.0180205f, 0.0760589f, 0.0059317f, 0.0078020f, 0.0536428f, -0.0101154f)
    /** B3: shape [3], row-major. */
    val B3 = floatArrayOf(-0.1037390f, -0.1190009f, -0.1136089f)

    private fun f(v: Float) = String.format(java.util.Locale.US, "%.7f", v)

    /** The 9 taps' mat3 (GLSL column-major: column c holds every output's weight for input c). */
    private fun mats(w: FloatArray): List<String> = (0 until 9).map { k ->
        val ky = k / 3
        val kx = k % 3
        "mat3(" + (0 until 3).joinToString(", ") { c ->
            (0 until 3).joinToString(", ") { o -> f(w[((o * 3 + c) * 3 + ky) * 3 + kx]) }
        } + ")"
    }

    private fun vec(b: FloatArray) = "vec3(${f(b[0])}, ${f(b[1])}, ${f(b[2])})"

    /** Offsets of tap k in texels: (kx - 1, ky - 1), y down the image. */
    private fun off(k: Int) = "vec2(${k % 3 - 1}.0, ${k / 3 - 1}.0)"

    /**
     * Pass 1 body (camera-sized target): needs `deb(vec2)` (the de-bloomed pixel) and `uTexel`.
     * Writes f1 * F1_SCALE.
     */
    fun pass1Glsl(): String {
        val m = mats(W1)
        val sum = (0 until 9).joinToString(" + ") { k -> "${m[k]} * deb(vUv + ${off(k)} * uTexel)" }
        return "void main(){ vec3 f = max(${vec(B1)} + $sum, 0.0);" +
            " gl_FragColor = vec4(clamp(f * ${f(F1_SCALE)}, 0.0, 1.0), 1.0); }"
    }

    /**
     * Pass 2 function `vec3 sciIllum(vec2 p, vec3 x)`: needs `uniform sampler2D uF1` and `uTexel`.
     * conv2 at the 3x3 around p from f1 at the 5x5, then conv3 and sigmoid, plus x.
     */
    fun pass2Glsl(): String {
        val m2 = mats(W2)
        val m3 = mats(W3)
        val sb = StringBuilder("vec3 sciIllum(vec2 p, vec3 x){")
        for (dy in -2..2) for (dx in -2..2) {
            sb.append(" vec3 a${dy + 2}${dx + 2} = texture2D(uF1, p + vec2($dx.0, $dy.0) * uTexel).rgb * ${f(1f / F1_SCALE)};")
        }
        for (k in 0 until 9) {
            val cy = k / 3 - 1
            val cx = k % 3 - 1
            val terms = (0 until 9).joinToString(" + ") { t ->
                "${m2[t]} * a${cy + t / 3 - 1 + 2}${cx + t % 3 - 1 + 2}"
            }
            sb.append(" vec3 g$k = a${cy + 2}${cx + 2} + max(${vec(B2)} + $terms, 0.0);")
        }
        val out = (0 until 9).joinToString(" + ") { k -> "${m3[k]} * g$k" }
        sb.append(" vec3 o = ${vec(B3)} + $out;")
        sb.append(" return clamp(1.0 / (1.0 + exp(-o)) + x, 0.0001, 1.0); }")
        return sb.toString()
    }
}
