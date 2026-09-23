package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.comissoes.service.ReguaService;
import br.com.fastshop.gan.parametros.domain.ContadorSequencia;
import br.com.fastshop.gan.parametros.domain.ParametroFilial;
import br.com.fastshop.gan.parametros.domain.TipoDocumentoId;
import br.com.fastshop.gan.parametros.repository.ContadorSequenciaRepository;
import br.com.fastshop.gan.parametros.repository.ParametroFilialRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a consulta somente-leitura de contador — equivalente a {@code ConsultaId()}. */
class ConsultaIdServiceTest {

    private ParametroFilialRepository parametroFilialRepository;
    private ContadorSequenciaRepository contadorSequenciaRepository;
    private ReguaService regua;
    private ConsultaIdService service;

    @BeforeEach
    void setUp() {
        parametroFilialRepository = mock(ParametroFilialRepository.class);
        contadorSequenciaRepository = mock(ContadorSequenciaRepository.class);
        regua = mock(ReguaService.class);
        service = new ConsultaIdService(parametroFilialRepository, contadorSequenciaRepository, regua);
    }

    @Test
    void tipoNaoNaListaDeInativasUsaSequence() {
        when(regua.contemValor("_SEQUENCES_INATIVAS", "NOTAFISCAL")).thenReturn(false);

        assertThat(service.usaSequence(TipoDocumentoId.NOTAFISCAL)).isTrue();
    }

    @Test
    void tipoNaListaDeInativasUsaCaminhoLegado() {
        when(regua.contemValor("_SEQUENCES_INATIVAS", "NOTAFISCAL")).thenReturn(true);

        assertThat(service.usaSequence(TipoDocumentoId.NOTAFISCAL)).isFalse();
    }

    @Test
    void consultaViaSequenceRetornaValorAtualSemIncrementar() {
        when(regua.contemValor("_SEQUENCES_INATIVAS", "DOCINT")).thenReturn(false);
        ContadorSequencia contador = new ContadorSequencia(TipoDocumentoId.DOCINT, "01");
        contador.setValor(42L);
        when(contadorSequenciaRepository.findByTipoAndFilial(TipoDocumentoId.DOCINT, "01"))
                .thenReturn(Optional.of(contador));

        assertThat(service.consultarUltimoId(TipoDocumentoId.DOCINT, 1, "01")).isEqualTo(42L);
    }

    @Test
    void consultaViaSequenceSemContadorAindaCriadoRetornaZero() {
        when(regua.contemValor("_SEQUENCES_INATIVAS", "DOCINT")).thenReturn(false);
        when(contadorSequenciaRepository.findByTipoAndFilial(TipoDocumentoId.DOCINT, "01"))
                .thenReturn(Optional.empty());

        assertThat(service.consultarUltimoId(TipoDocumentoId.DOCINT, 1, "01")).isEqualTo(0L);
    }

    @Test
    void consultaViaLegadoLeDoParametroFilial() {
        when(regua.contemValor("_SEQUENCES_INATIVAS", "NOTAFISCAL")).thenReturn(true);
        ParametroFilial parametro = new ParametroFilial();
        parametro.setPnf(777L);
        when(parametroFilialRepository.findByEmpresaAndFilial(1, "01")).thenReturn(Optional.of(parametro));

        assertThat(service.consultarUltimoId(TipoDocumentoId.NOTAFISCAL, 1, "01")).isEqualTo(777L);
    }

    @Test
    void consultaViaLegadoSemParametroCadastradoLancaExcecao() {
        when(regua.contemValor("_SEQUENCES_INATIVAS", "NOTAFISCAL")).thenReturn(true);
        when(parametroFilialRepository.findByEmpresaAndFilial(1, "01")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.consultarUltimoId(TipoDocumentoId.NOTAFISCAL, 1, "01"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Avise o CPD");
    }
}
