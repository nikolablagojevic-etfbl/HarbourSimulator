package ship.service;

import harbour.cell.Cell;
import ship.Ship;

import java.io.Serializable;

/**
 * ServiceShip klasa predstavlja klasu koja je bazna za drzavna plovila. Implementira metode iz Siren intefejsa.
 * Ship klasa moze da ima instansu nekog podobjekta ove klase sto cini kompoziciju. Kompozicija sprijecava
 * da se stvori mnogo podklasa klase Ship, koje bi bile sustinski nepotrebne.
 */
public abstract class ServiceShip implements Siren, Serializable {

    private static final long serialVersionUID = 1L;

    private final ShipPriority priority;
    private volatile boolean siren;

    /**
     * Ova responseTarget promjenljiva postaje != null kada plovilo ima status RESPONDING. Oznacava celiju
     * gdje se RESPONDING plovilo mora parkirati."
     */
    private transient volatile Cell responseTarget;

    /**
     * Oznacava celiju na kojem se desio incident kako bi RESPONDING plovila razlicitog tipa mogla znati o kojem
     * se incidentu radi i da mijenjaju parking mjesta ukoliko su razlicitih prioriteta.
     */
    private transient volatile Cell incidentAnchor;

    protected ServiceShip(ShipPriority priority) {
        this.priority = priority;
    }

    //getteri i setteri

    public Cell getResponseTarget() {
        return responseTarget;
    }

    public void setResponseTarget(Cell responseTarget) {
        this.responseTarget = responseTarget;
    }

    public Cell getIncidentAnchor() {
        return incidentAnchor;
    }

    public void setIncidentAnchor(Cell incidentAnchor) {
        this.incidentAnchor = incidentAnchor;
    }

    public ShipPriority getPriority() {
        return priority;
    }

    /**
     * Implementacija metodi iz siren interfejsa. Isto ponasanje za sve podklase, te je ovdje izvrsena
     * implementacija.
     */

    @Override
    public void sirenOn() {
        siren = true;
    }

    @Override
    public void sirenOff() {
        siren = false;
    }

    @Override
    public boolean isSiren() {
        return siren;
    }

    public void onServiceTick(ServiceTickContext ctx, Ship self) {
    }
}
