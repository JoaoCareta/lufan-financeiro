package finance

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import org.slf4j.LoggerFactory

/** O que o [block] escreve no log [name]: o nível, a mensagem e o texto da exceção, quando ela vai junto. */
fun logged(name: String, block: () -> Unit): List<String> {
    val logger = LoggerFactory.getLogger(name) as Logger
    val lines = ListAppender<ILoggingEvent>().also {
        it.start()
        logger.addAppender(it)
    }
    try {
        block()
    } finally {
        logger.detachAppender(lines)
    }
    return lines.list.map { "${it.level} ${it.formattedMessage}${it.throwableProxy?.message.orEmpty()}" }
}
