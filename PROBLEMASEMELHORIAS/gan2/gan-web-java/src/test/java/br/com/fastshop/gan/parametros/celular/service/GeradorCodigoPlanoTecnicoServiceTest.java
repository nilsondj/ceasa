package br.com.fastshop.gan.parametros.celular.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.parametros.celular.domain.SequenciaTecnicaFtabcel;
import br.com.fastshop.gan.parametros.celular.repository.SequenciaTecnicaFtabcelRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Valida a geração/truncamento de {@code CCODPLA}, equivalente a {@code aCertCCodPla(pegaid(...))}. */
class GeradorCodigoPlanoTecnicoServiceTest {

    @Test
    void incrementaEFormataSemTruncarQuandoAte6Digitos() {
        SequenciaTecnicaFtabcelRepository repository = mock(SequenciaTecnicaFtabcelRepository.class);
        SequenciaTecnicaFtabcel sequencia = new SequenciaTecnicaFtabcel();
        sequencia.setValor(999L);
        when(repository.findById("ftabcel")).thenReturn(Optional.of(sequencia));

        String codigo = new GeradorCodigoPlanoTecnicoService(repository).gerar();

        assertThat(codigo).isEqualTo("1000");
    }

    @Test
    void truncaParaOsUltimos6DigitosQuandoUltrapassaOLimite() {
        SequenciaTecnicaFtabcelRepository repository = mock(SequenciaTecnicaFtabcelRepository.class);
        SequenciaTecnicaFtabcel sequencia = new SequenciaTecnicaFtabcel();
        sequencia.setValor(12345678L);
        when(repository.findById("ftabcel")).thenReturn(Optional.of(sequencia));

        String codigo = new GeradorCodigoPlanoTecnicoService(repository).gerar();

        // 12345678 + 1 = 12345679 -> ultimos 6 digitos
        assertThat(codigo).isEqualTo("345679");
        assertThat(codigo).hasSize(6);
    }

    @Test
    void iniciaDoZeroQuandoNaoHaSequenciaAnterior() {
        SequenciaTecnicaFtabcelRepository repository = mock(SequenciaTecnicaFtabcelRepository.class);
        when(repository.findById("ftabcel")).thenReturn(Optional.empty());

        String codigo = new GeradorCodigoPlanoTecnicoService(repository).gerar();

        assertThat(codigo).isEqualTo("1");
    }
}
