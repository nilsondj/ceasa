package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

/** Valida lCusto_por_Filial (RFS37004, rcusto.prg:622). */
class CustoPorFilialServiceTest {

    private final CustoPorFilialService service = new CustoPorFilialService();

    @Test
    void filialNaListaDeExcecaoUsaCustoPorFilial() {
        assertThat(service.custoPorFilial("14", Set.of("14", "63"))).isTrue();
    }

    @Test
    void filialForaDaListaUsaCustoAgregadoPorUf() {
        assertThat(service.custoPorFilial("01", Set.of("14", "63"))).isFalse();
    }

    @Test
    void listaVaziaNuncaUsaCustoPorFilial() {
        assertThat(service.custoPorFilial("14", Set.of())).isFalse();
    }
}
