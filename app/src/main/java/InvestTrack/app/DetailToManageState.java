package InvestTrack.app;

/** Lleva el identificador de una inversión desde su ficha hasta la pantalla de gestión. */
public class DetailToManageState {
  public String assetId;

  public DetailToManageState(String assetId) {
    this.assetId = assetId;
  }
}
