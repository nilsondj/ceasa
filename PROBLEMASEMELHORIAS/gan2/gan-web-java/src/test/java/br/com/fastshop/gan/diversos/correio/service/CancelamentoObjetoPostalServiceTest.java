package br.com.fastshop.gan.diversos.correio.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.diversos.correio.domain.ObjetoPostal;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Valida que o cancelamento zera só os campos de uso, preservando o pré-cadastro do objeto. */
class CancelamentoObjetoPostalServiceTest {

    private final CancelamentoObjetoPostalService service = new CancelamentoObjetoPostalService();

    @Test
    void zeraCamposDeUsoMasPreservaPreCadastro() {
        ObjetoPostal objeto = new ObjetoPostal();
        objeto.setNumeroSequencial(10L);
        objeto.setFilialObjeto("01");
        objeto.setTipo("S");
        objeto.setEmpresa(1);
        objeto.setFilial("01");
        objeto.setNumeroDocumento(555L);
        objeto.setSerie("1");
        objeto.setData(LocalDate.now());
        objeto.setRomaneio(999L);
        objeto.setPeso(new BigDecimal("1.5"));
        objeto.setValor(new BigDecimal("100.00"));

        service.cancelar(objeto);

        assertThat(objeto.getEmpresa()).isNull();
        assertThat(objeto.getFilial()).isNull();
        assertThat(objeto.getNumeroDocumento()).isEqualTo(0L);
        assertThat(objeto.getSerie()).isNull();
        assertThat(objeto.getData()).isNull();
        assertThat(objeto.getRomaneio()).isNull();
        assertThat(objeto.getPeso()).isNull();
        assertThat(objeto.getValor()).isNull();
        assertThat(objeto.disponivel()).isTrue();

        // pré-cadastro preservado
        assertThat(objeto.getNumeroSequencial()).isEqualTo(10L);
        assertThat(objeto.getFilialObjeto()).isEqualTo("01");
        assertThat(objeto.getTipo()).isEqualTo("S");
    }
}
