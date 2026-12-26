import com.github.jvsena42.loopky.domain.model.*
import com.atilika.kuromoji.ipadic.Tokenizer
import java.text.Normalizer

fun main() {
 val t=Tokenizer()
 JapaneseAnswerSupport.dictionaryReader={str->
   val sb=StringBuilder()
   var unknown=false
   for (token in t.tokenize(Normalizer.normalize(str,Normalizer.Form.NFKC))) {
     if(token.surface.none { it.isLetterOrDigit() || it == 'ー' }) continue
     val read=token.reading?.takeIf { it != "*" } ?:token.surface
     if(read.any { it in '\u3400'..'\u9FFF' }) { unknown=true; break }
     sb.append(read)
   }
   if(unknown) null else JapaneseAnswerSupport.hiragana(sb.toString())
 }
 check(JapaneseAnswerSupport.fromRomaji("gakkou")=="がっこう")
 check(JapaneseAnswerSupport.fromRomaji("ko-hi-",true)=="コーヒー")
 check(JapaneseAnswerSupport.fromRomaji("shashin")=="しゃしん")
 check(JapaneseAnswerSupport.fromRomaji("konnichiwa")=="こんにちわ")
 check(SpeakMatcher.match("猫","ねこ","ja-JP").correct)
 check(SpeakMatcher.match("学校","がっこう","ja-JP").correct)
 check(SpeakMatcher.match("私は学生です","わたしはがくせいです","ja-JP").correct)
 check(!SpeakMatcher.match("犬","ねこ","ja-JP").correct)
 check(!SpeakMatcher.match("おばさん","おばあさん","ja-JP").correct)
 check(!SpeakMatcher.match("猫","ねこ","en-GB").correct)
 println("PASS: Kotlin romaji input and offline Kuromoji speech transcript matching")
}
