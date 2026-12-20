package com.igprod.solaris.core.model

/**
 * What a NAS looks like, so the app can show a picture of the user's real model. Synology's models
 * share a few designs: colour, a closed front or visible drive trays, the number of bays, the rack
 * height. [of] knows every model that DSM 6.2 to 7.4 supports (Synology's download archive) and
 * guesses a newer model from its name and bay count.
 */
enum class NasLook {
    OneBayWhite,
    OneBayBlack,
    TwoBayWhite,

    /** Black 2-bay unit with a closed front cover (DS224+, DS223). */
    TwoBayBlack,

    /** Black 2-bay unit with its two drive trays in view (DS720+, DS723+). */
    TwoBayTrays,

    /** Black 4-bay unit with a ribbed closed front (DS423, DS420j). */
    FourBayGrille,

    /** 4-bay unit with a glossy black front cover (DS416play, DS916+). */
    FourBayGlossy,
    FourBayTrays,
    FiveBayTrays,

    /** Status lights in a strip across the top of the front, trays below (DS1517+). */
    FiveBayTopBar,
    SixBayTopBar,
    EightBayTopBar,

    /** Twelve trays in two columns of six (DS2422+, DS3622xs+). */
    TwelveBayTower,

    /** Small closed unit for 2.5-inch drives (DS419slim). */
    SlimCube,

    /** Six 2.5-inch trays in view (DS620slim). */
    SixBaySlim,
    DvaFourBay,
    Rack1U2Bay,
    Rack1U4Bay,
    Rack2U8Bay,
    Rack2U12Bay,
    Rack3U16Bay,
    Rack1UFlash,
    Rack2UFlash,

    /** Rack units whose front hides behind a slatted bezel (RS1626xs+, FS6420, HD6500). */
    RackBezel1U,
    RackBezel2U,
    RackBezel4U,
    ;

    companion object {
        /** Look of [model] ("DS720+", "RS1221+"); [bays] is the bay count DSM reports, 0 when unknown. */
        fun of(model: String, bays: Int = 0): NasLook {
            val name = model.trim().uppercase().replace(" ", "")
            return KNOWN[name] ?: guess(name, bays)
        }

        private val KNOWN: Map<String, NasLook> = buildMap {
            fun look(look: NasLook, vararg models: String) = models.forEach { put(it, look) }
            look(OneBayWhite, "DS112J", "DS115J", "DS119J", "DS120J")
            look(OneBayBlack, "DS111", "DS112", "DS112+", "DS114", "DS115", "DS116", "DS118", "DS124")
            look(
                TwoBayWhite,
                "DS211J", "DS212J", "DS213J", "DS213AIR", "DS214SE", "DS215J", "DS216J", "DS216SE", "DS218J",
                "DS220J", "DS223J",
            )
            look(
                TwoBayBlack,
                "DS211", "DS211+", "DS212", "DS212+", "DS213", "DS213+", "DS214", "DS214+", "DS214PLAY",
                "DS215+", "DS216", "DS216+", "DS216+II", "DS216PLAY", "DS218", "DS218+", "DS218PLAY", "DS220+",
                "DS223", "DS224+", "DS225+", "NVR216", "NVR1218",
            )
            look(
                TwoBayTrays,
                "DS712+", "DS713+", "DS715", "DS716+", "DS716+II", "DS718+", "DS720+", "DS723+", "DS725+",
                "DS725NEO+", "DVA1622",
            )
            look(FourBayGrille, "DS411J", "DS413J", "DS414J", "DS416J", "DS418J", "DS420J", "DS423")
            look(FourBayGlossy, "DS415PLAY", "DS416", "DS416PLAY", "DS916+")
            look(
                FourBayTrays,
                "DS411", "DS411+", "DS411+II", "DS412+", "DS413", "DS414", "DS415+", "DS418", "DS418PLAY",
                "DS420+", "DS423+", "DS425+", "DS918+", "DS920+", "DS923+", "DS925+", "DS925NEO+",
            )
            look(FiveBayTrays, "DS1019+", "DS1520+", "DS1522+", "DS1525+", "DS1525NEO+")
            look(FiveBayTopBar, "DS1511+", "DS1512+", "DS1513+", "DS1515", "DS1515+", "DS1517", "DS1517+")
            look(SixBayTopBar, "DS1618+", "DS1621+", "DS1621XS+", "DS3018XS")
            look(
                EightBayTopBar,
                "DS1812+", "DS1813+", "DS1815+", "DS1817", "DS1817+", "DS1819+", "DS1821+", "DS1823XS+",
                "DS1825+", "DS1825NEO+", "DS2015XS",
            )
            look(
                TwelveBayTower,
                "DS2411+", "DS2413+", "DS2415+", "DS2419+", "DS2419+II", "DS2422+", "DS3611XS", "DS3612XS",
                "DS3615XS", "DS3617XS", "DS3617XSII", "DS3622XS+", "FS1018",
            )
            look(SlimCube, "DS411SLIM", "DS414SLIM", "DS416SLIM", "DS419SLIM")
            look(SixBaySlim, "DS620SLIM", "FS200T")
            look(DvaFourBay, "DVA3219", "DVA3221")
            look(Rack1U2Bay, "RS212", "RS214", "RS217")
            look(
                Rack1U4Bay,
                "RS411", "RS812", "RS812+", "RS812RP+", "RS814", "RS814+", "RS814RP+", "RS815", "RS815+",
                "RS815RP+", "RS816", "RS818+", "RS818RP+", "RS819", "RS820+", "RS820RP+", "RS822+", "RS822RP+",
                "RS826+", "RS826RP+", "RS422+", "RS1619XS+",
            )
            look(Rack2U8Bay, "RS1219+", "RS1221+", "RS1221RP+", "RS1226+", "RS1226RP+")
            look(
                Rack2U12Bay,
                "RS2211+", "RS2211RP+", "RS2212+", "RS2212RP+", "RS2414+", "RS2414RP+", "RS2416+", "RS2416RP+",
                "RS2418+", "RS2418RP+", "RS2421+", "RS2421RP+", "RS2423+", "RS2423RP+", "RS2423RP+II",
                "RS3411XS", "RS3411RPXS", "RS3412XS", "RS3412RPXS", "RS3413XS+", "RS3614XS", "RS3614RPXS",
                "RS3614XS+", "RS3617XS", "RS3617RPXS", "RS3617XS+", "RS3618XS", "RS3621XS+", "RS3621RPXS",
                "RS10613XS+", "RS18016XS+", "RS18017XS+", "SA3200D", "SA3400", "SA3400D", "SA3410", "SA3600",
                "SA3610", "SA6400",
            )
            look(Rack3U16Bay, "RS2818RP+", "RS2821RP+", "RS2825RP+", "RS4017XS+", "RS4021XS+")
            look(Rack1UFlash, "FS2500")
            look(Rack2UFlash, "FS2017", "FS3017", "FS3400", "FS3410", "FS3600", "FS6400")
            look(RackBezel1U, "RS1626XS+", "RC18015XS+")
            look(RackBezel2U, "RS3626XS", "RS4826XS+", "FS3420", "FS6420", "DVA7400")
            look(RackBezel4U, "HD6500", "RS6426XS+", "RS11626XS+")
        }

        /** A model this table does not know yet, from its series and bay count. */
        private fun guess(name: String, bays: Int): NasLook {
            val count = if (bays > 0) bays else baysFromModel(name)
            return when {
                name.startsWith("HD") -> RackBezel4U
                name.startsWith("FS") -> if (count <= 12) Rack1UFlash else Rack2UFlash
                name.startsWith("SA") || name.startsWith("UC") -> Rack2U12Bay
                name.startsWith("RS") || name.startsWith("RC") || name.startsWith("RX") -> when {
                    count <= 2 -> Rack1U2Bay
                    count <= 4 -> Rack1U4Bay
                    count <= 8 -> Rack2U8Bay
                    count <= 12 -> Rack2U12Bay
                    else -> Rack3U16Bay
                }
                name.startsWith("DVA") -> if (count >= 4) DvaFourBay else TwoBayTrays
                name.startsWith("NVR") -> TwoBayBlack
                "SLIM" in name -> if (count >= 6) SixBaySlim else SlimCube
                else -> desktop(name, count)
            }
        }

        /** j and se units are white up to two bays; the 4-bay j units are black with a ribbed front. */
        private fun desktop(name: String, count: Int): NasLook {
            val budget = name.endsWith("J") || name.endsWith("SE")
            return when {
                count <= 1 -> if (budget) OneBayWhite else OneBayBlack
                count == 2 -> when {
                    budget -> TwoBayWhite
                    name.startsWith("DS7") -> TwoBayTrays
                    else -> TwoBayBlack
                }
                count <= 4 -> if (name.endsWith("J")) FourBayGrille else FourBayTrays
                count == 5 -> FiveBayTrays
                count == 6 -> SixBayTopBar
                count <= 8 -> EightBayTopBar
                else -> TwelveBayTower
            }
        }

        /**
         * Desktop model names carry the bay count: DS1xx 1 bay, DS2xx and DS7xx 2, DS4xx and DS9xx 4,
         * DS10xx and DS15xx 5, DS16xx 6, DS17xx to DS20xx 8, DS24xx and up 12. Surveillance units:
         * DVA3xxx have 4 bays, DVA1xxx and NVR units 2.
         */
        private fun baysFromModel(name: String): Int {
            val digits = Regex("""^[A-Z]+(\d{3,5})""").find(name)?.groupValues?.get(1) ?: return 2
            if (name.startsWith("DVA") || name.startsWith("NVR")) return if (digits.startsWith("3")) 4 else 2
            // 1U rack units: RS2xx have 2 bays, RS4xx and RS8xx 4.
            if (name.startsWith("R") && digits.length == 3) return if (digits[0] == '2') 2 else 4
            return if (digits.length == 3) {
                when (digits[0]) {
                    '1' -> 1
                    '4', '9' -> 4
                    else -> 2
                }
            } else {
                when (digits.take(2).toInt()) {
                    in 10..15 -> 5
                    16 -> 6
                    in 17..20 -> 8
                    else -> 12
                }
            }
        }
    }
}
