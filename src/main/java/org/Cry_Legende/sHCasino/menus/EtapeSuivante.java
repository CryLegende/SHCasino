package org.Cry_Legende.sHCasino.menus;

/**
 * Ce que le menu d'une machine montre comme prochaine chose à faire à son propriétaire : remplir la caisse tant qu'elle ne
 * couvre pas le plus gros gain de la machine, puis ouvrir la machine. Une fois les deux faits, rien n'est mis en avant.
 */
public enum EtapeSuivante {
    CAISSE,
    OUVERTURE,
    AUCUNE;

    /**
     * @param caisseCouverte la caisse de l'île couvre ce que la machine peut payer ; {@code null} quand la machine ne paie rien
     *                       de sa caisse (un duel de Pile ou Face), donc que la caisse n'est pas une étape
     * @param ouverte        la machine est ouverte aux visiteurs
     */
    public static EtapeSuivante de(Boolean caisseCouverte, boolean ouverte) {
        if (Boolean.FALSE.equals(caisseCouverte)) {
            return CAISSE;
        }
        return ouverte ? AUCUNE : OUVERTURE;
    }
}
