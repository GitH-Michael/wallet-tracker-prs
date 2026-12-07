package app.wallettracker

import app.wallettracker.domain.BtcXpub
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket #16: xpub/ypub/zpub parsing and address derivation against the published test vectors. */
class BtcXpubTest {

    /** BIP32 test vectors 1 and 2 (github.com/bitcoin/bips/blob/master/bip-0032.mediawiki): public derivation steps. */
    @Test
    fun bip32Vectors() {
        // Vector 1: M/0H → M/0H/1
        val m0h = "xpub68Gmy5EdvgibQVfPdqkBBCHxA5htiqg55crXYuXoQRKfDBFA1WEjWgP6LHhwBZeNK1VTsfTFUHCdrfp1bgwQ9xv5ski8PX9rL2dZXvgGDnw"
        assertEquals(
            "xpub6ASuArnXKPbfEwhqN6e3mwBcDTgzisQN1wXN9BJcM47sSikHjJf3UFHKkNAWbWMiGj7Wf5uMash7SyYq527Hqck2AxYysAA7xmALppuCkwQ",
            BtcXpub.parse(m0h)!!.child(1).serialize(),
        )
        // Vector 1: M/0H/1/2H → M/0H/1/2H/2 → M/0H/1/2H/2/1000000000
        val m0h12h = "xpub6D4BDPcP2GT577Vvch3R8wDkScZWzQzMMUm3PWbmWvVJrZwQY4VUNgqFJPMM3No2dFDFGTsxxpG5uJh7n7epu4trkrX7x7DogT5Uv6fcLW5"
        val two = BtcXpub.parse(m0h12h)!!.child(2)
        assertEquals("xpub6FHa3pjLCk84BayeJxFW2SP4XRrFd1JYnxeLeU8EqN3vDfZmbqBqaGJAyiLjTAwm6ZLRQUMv1ZACTj37sR62cfN7fe5JnJ7dh8zL4fiyLHV", two.serialize())
        assertEquals(
            "xpub6H1LXWLaKsWFhvm6RVpEL9P4KfRZSW7abD2ttkWP3SSQvnyA8FSVqNTEcYFgJS2UaFcxupHiYkro49S8yGasTvXEYBVPamhGW6cFJodrTHy",
            two.child(1_000_000_000).serialize(),
        )
        // Vector 2: M → M/0
        val master = "xpub661MyMwAqRbcFW31YEwpkMuc5THy2PSt5bDMsktWQcFF8syAmRUapSCGu8ED9W6oDMSgv6Zz8idoc4a6mr8BDzTJY47LJhkJ8UB7WEGuduB"
        assertEquals(
            "xpub69H7F5d8KSRgmmdJg2KhpAK8SR3DjMwAdkxj3ZuxV27CprR9LgpeyGmXUbC6wb7ERfvrnKZjXoUmmDznezpbZb7ap6r1D3tgFxHmwMkQTPH",
            BtcXpub.parse(master)!!.child(0).serialize(),
        )
    }

    private val abandonAbout = "abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about"

    /** BIP84 test vector (github.com/bitcoin/bips/blob/master/bip-0084.mediawiki), mnemonic [abandonAbout]. */
    @Test
    fun bip84Vectors() {
        val k = BtcXpub.parse("zpub6rFR7y4Q2AijBEqTUquhVz398htDFrtymD9xYYfG1m4wAcvPhXNfE3EfH1r1ADqtfSdVCToUG868RvUUkgDKf31mGDtKsAYz2oz2AGutZYs")!!
        assertEquals(BtcXpub.Kind.ZPUB, k.kind)
        assertEquals("bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu", k.address(0, 0))
        assertEquals("bc1qnjg0jd8228aq7egyzacy8cys3knf9xvrerkf9g", k.address(0, 1))
        assertEquals("bc1q8c6fshw2dlwun7ekn9qwf37cu2rn755upcp6el", k.address(1, 0))
        assertEquals(listOf("bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu", "bc1qnjg0jd8228aq7egyzacy8cys3knf9xvrerkf9g"), k.addresses(0).take(2).toList())
    }

    /**
     * BIP49 mainnet, mnemonic [abandonAbout], account m/49'/0'/0': the published ypub and its first address, as listed
     * by the SLIP-0132 / Trezor and iancoleman.io BIP39 tool vectors (BIP49's own vector is testnet).
     */
    @Test
    fun bip49Vectors() {
        val k = BtcXpub.parse("ypub6Ww3ibxVfGzLrAH1PNcjyAWenMTbbAosGNB6VvmSEgytSER9azLDWCxoJwW7Ke7icmizBMXrzBx9979FfaHxHcrArf3zbeJJJUZPf663zsP")!!
        assertEquals(BtcXpub.Kind.YPUB, k.kind)
        assertEquals("37VucYSaXLCAsxYyAPfbSi9eh4iEcbShgf", k.address(0, 0))
    }

    @Test
    fun xpubGivesLegacyAddresses() {
        // BIP44 account m/44'/0'/0' of [abandonAbout]; first receive address 1LqBGSKuX5yYUonjxT5qGfpUsXKYYWeabA.
        val k = BtcXpub.parse("xpub6BosfCnifzxcFwrSzQiqu2DBVTshkCXacvNsWGYJVVhhawA7d4R5WSWGFNbi8Aw6ZRc1brxMyWMzG3DSSSSoekkudhUd9yLb6qx39T9nMdj")!!
        assertEquals(BtcXpub.Kind.XPUB, k.kind)
        assertEquals("1LqBGSKuX5yYUonjxT5qGfpUsXKYYWeabA", k.address(0, 0))
    }

    @Test
    fun refusesWhatIsNotAMainnetXpub() {
        val zpub = "zpub6rFR7y4Q2AijBEqTUquhVz398htDFrtymD9xYYfG1m4wAcvPhXNfE3EfH1r1ADqtfSdVCToUG868RvUUkgDKf31mGDtKsAYz2oz2AGutZYs"
        assertTrue(BtcXpub.isValid(zpub))
        assertFalse("bad checksum", BtcXpub.isValid(zpub.dropLast(1) + "t"))
        assertNull("descriptor", BtcXpub.parse("tr($zpub)"))
        // tpub (testnet), BIP32 vector 1 master on testnet
        assertNull(BtcXpub.parse("tpubD6NzVbkrYhZ4XgiXtGrdW5XDAPFCL9h7we1vwNCpn8tGbBcgfVYjXyhWo4E1xkh56hjod1RhGjxbaTLV3X4FyWuejifB9jusQ46QzG87VKp"))
        assertFalse("an address is not a key", BtcXpub.isValid("bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu"))
    }
}
