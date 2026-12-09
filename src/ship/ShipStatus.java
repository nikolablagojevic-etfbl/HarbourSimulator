package ship;

public enum ShipStatus {
    /** Ulazi u luku i trazi slobodan dock. */
    ENTERING,
    /** Privezan na dock-u. */
    DOCKED,
    /** Exiting status ima brod koji je odabran da napusti luku. */
    EXITING,
    /** Wanted plovilo koje je uhvaceno dobija ovaj status. Napusta luku. */
    ESCORTED,
    /** Ovaj status ima plovilo koje je u incidentu. Ima i wanted plovilo i plovilo obalske straze
     * kada je uhvaceno wanted plovilo i dok se pravi izvjestaj. */
    INCIDENT,
    /** Imaju vatrogasno plovilo, obalska straza i carina kada idu ka mjestu nezgode. */
    RESPONDING,
    /** Terminiran thread. Plovilo izaslo iz luke */
    EXITED
}
