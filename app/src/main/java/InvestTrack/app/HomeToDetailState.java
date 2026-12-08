package InvestTrack.app;

/** Indica qué inversión se seleccionó en la cartera manual para mostrar su ficha. */
public class HomeToDetailState {
  public String assetId;

  public HomeToDetailState(String assetId) {
    this.assetId = assetId;
  }
}
