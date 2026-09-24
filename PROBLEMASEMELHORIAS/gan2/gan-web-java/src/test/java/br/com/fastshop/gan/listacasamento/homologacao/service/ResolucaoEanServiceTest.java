package br.com.fastshop.gan.listacasamento.homologacao.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.listacasamento.homologacao.domain.RegistroCodigoBarras;
import org.junit.jupiter.api.Test;

/** Valida {@code Retorna_EAN()}: CODBAR vs. CBARRA conforme reetiquetagem/divergência/contexto. */
class ResolucaoEanServiceTest {

    private final ResolucaoEanService service = new ResolucaoEanService();

    private RegistroCodigoBarras registro(String comercial, String original, boolean reetiquetado) {
        RegistroCodigoBarras r = new RegistroCodigoBarras();
        r.setCodigoBarraComercial(comercial);
        r.setCodigoBarraOriginalFabricante(original);
        r.setReetiquetado(reetiquetado);
        return r;
    }

    @Test
    void semOriginalDivergenteRetornaComercial() {
        RegistroCodigoBarras r = registro("111", "111", false);

        assertThat(service.resolver(r, false)).isEqualTo("111");
    }

    @Test
    void reetiquetadoParaPedidoCompraRetornaOriginal() {
        RegistroCodigoBarras r = registro("222", "111", true);

        assertThat(service.resolver(r, true)).isEqualTo("111");
    }

    @Test
    void reetiquetadoForaDePedidoCompraRetornaComercial() {
        RegistroCodigoBarras r = registro("222", "111", true);

        assertThat(service.resolver(r, false)).isEqualTo("222");
    }

    @Test
    void divergenteENaoReetiquetadoPrefereOriginal() {
        RegistroCodigoBarras r = registro("222", "111", false);

        assertThat(service.resolver(r, false)).isEqualTo("111");
    }

    @Test
    void semOriginalCadastradoRetornaComercial() {
        RegistroCodigoBarras r = registro("222", null, false);

        assertThat(service.resolver(r, false)).isEqualTo("222");
    }
}
