package ship.service;

import ship.Ship;
import ship.ShipStatus;


public class CoastalGuard extends ServiceShip {

    private static final long serialVersionUID = 1L;

    /**
     * Tranzijentni wantedList znaci da se pri svakom kreianju plovila obalske straze mora incijalizovati
     * frisak WantedList. Ovo je i normalno ponasanje jer moze doci do izmjena same liste i ne treba pronositi
     * iz simulaciju u simulaciju stare podatke.
     */
    private transient WantedList wantedList;

    public CoastalGuard(WantedList wantedList) {
        super(ShipPriority.COASTAL_GUARD);
        this.wantedList = wantedList;
    }

    public WantedList getWantedList() {
        return wantedList;
    }

    public void setWantedList(WantedList wantedList) {
        this.wantedList = wantedList;
    }

    public boolean isWanted(String imo) {
        return wantedList != null && wantedList.isWanted(imo);
    }

    /**
     * onServiceTick metoda uzima brod lijevo, ravno i desno od sebe i pravi listu mogucih wanted brodova.
     * Provjeri sve brodove u tom nizu, ako je jedan od njih wanted onda poziva beginPursuit metodu za potjeru.
     */
    @Override
    public void onServiceTick(ServiceTickContext ctx, Ship self) {
        if (self.getStatus() == ShipStatus.RESPONDING) {
            return;
        }
        Ship[] candidates = {ctx.shipToTheRight(self), ctx.shipAhead(self), ctx.shipToTheLeft(self)};
        for (Ship candidate : candidates) {
            if (candidate != null && candidate.getStatus() != ShipStatus.ESCORTED
                    && isWanted(candidate.getImo())) {
                ctx.beginPursuit(self, candidate);
                return;
            }
        }
    }
}
