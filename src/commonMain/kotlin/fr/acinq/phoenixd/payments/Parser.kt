package fr.acinq.phoenixd.payments

import fr.acinq.bitcoin.utils.Try
import fr.acinq.lightning.wire.OfferTypes
import io.ktor.http.*

object Parser {
    fun parseEmailLikeAddress(input: String): Pair<String, String>? {
        if (!input.contains("@", ignoreCase = true)) return null

        // Ignore excess input, including additional lines, and leading/trailing whitespace
        val line = input.lines().firstOrNull { it.isNotBlank() }?.trim()
        val token = line?.split("\\s+".toRegex())?.firstOrNull()

        if (token.isNullOrBlank()) return null

        val components = token.split("@")
        if (components.size != 2) {
            return null
        }

        val username = components[0].lowercase().dropWhile { it == '₿' }
        val domain = components[1].lowercase()
        // The address is used to build urls and dns names: characters like '/', '?', '#' or ':' must not let it point
        // to anything else than the lnurl or BIP353 record of this user on this domain.
        if (!usernameRegex.matches(username) || domain.length > 253 || !domainRegex.matches(domain)) return null
        return username to domain
    }

    /** Characters allowed in the username of lightning addresses (LUD-16). */
    private val usernameRegex = Regex("[a-z0-9._+-]+")

    /** A domain name with at least two labels, made of letters, digits and hyphens. */
    private val domainRegex = Regex("([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?")

    fun parseBip21Offer(uri: String): OfferTypes.Offer? {
        val url = Url(uri)
        if (url.protocol.name != "bitcoin") return null
        return url.parameters["lno"]?.let {
            when (val offer = OfferTypes.Offer.decode(it)) {
                is Try.Success -> offer.result
                is Try.Failure -> null
            }
        }
    }
}