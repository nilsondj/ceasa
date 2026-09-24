package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.parametros.domain.ContadorSequencia;
import br.com.fastshop.gan.parametros.domain.ParametroFilial;
import br.com.fastshop.gan.parametros.domain.TipoDocumentoId;
import br.com.fastshop.gan.parametros.repository.ContadorSequenciaRepository;
import br.com.fastshop.gan.parametros.repository.ParametroFilialRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida o gerador de identificadores — equivalente a {@code PegaId()}. */
class GeradorIdServiceTest {

    private ParametroFilialRepository parametroFilialRepository;
    private ContadorSequenciaRepository contadorSequenciaRepository;
    private ConsultaIdService consultaIdService;
    private RotacaoSerieService rotacaoSerieService;
    private GeradorIdService service;
    private ParametroFilial parametro;

    @BeforeEach
    void setUp() {
        parametroFilialRepository = mock(ParametroFilialRepository.class);
        contadorSequenciaRepository = mock(ContadorSequenciaRepository.class);
        consultaIdService = mock(ConsultaIdService.class);
        rotacaoSerieService = mock(RotacaoSerieService.class);
        service = new GeradorIdService(parametroFilialRepository, contadorSequenciaRepository,
                consultaIdService, rotacaoSerieService);

        when(parametroFilialRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(contadorSequenciaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        parametro = new ParametroFilial();
        parametro.setEmpresa(1);
        parametro.setFilial("01");
        parametro.setPserie("1");
        parametro.setPserienfe("1");
        when(parametroFilialRepository.buscarComLock(1, "01")).thenReturn(Optional.of(parametro));
    }

    @Test
    void caminhoLegadoIncrementaOCampoDoTipo() {
        when(consultaIdService.usaSequence(TipoDocumentoId.NFSERVICO)).thenReturn(false);
        parametro.setPnfE(5L);

        long novoId = service.gerarProximoId(TipoDocumentoId.NFSERVICO, 1, "01");

        assertThat(novoId).isEqualTo(6L);
        assertThat(parametro.getPnfE()).isEqualTo(6L);
    }

    @Test
    void caminhoLegadoReiniciaEm1AoEstourarOLimite() {
        when(consultaIdService.usaSequence(TipoDocumentoId.NFSERVICO)).thenReturn(false);
        parametro.setPnfE(TipoDocumentoId.NFSERVICO.getLimite());

        long novoId = service.gerarProximoId(TipoDocumentoId.NFSERVICO, 1, "01");

        assertThat(novoId).isEqualTo(1L);
    }

    @Test
    void nfs2AgoraTemProtecaoDeOverflowCorrecaoDeliberada() {
        when(consultaIdService.usaSequence(TipoDocumentoId.NFS2)).thenReturn(false);
        parametro.setPnfB(TipoDocumentoId.NFS2.getLimite());

        long novoId = service.gerarProximoId(TipoDocumentoId.NFS2, 1, "01");

        assertThat(novoId).isEqualTo(1L);
    }

    @Test
    void caminhoSequenceCriaContadorNaPrimeiraChamada() {
        when(consultaIdService.usaSequence(TipoDocumentoId.DOCINT)).thenReturn(true);
        when(contadorSequenciaRepository.buscarComLock(TipoDocumentoId.DOCINT, "01")).thenReturn(Optional.empty());

        long novoId = service.gerarProximoId(TipoDocumentoId.DOCINT, 1, "01");

        assertThat(novoId).isEqualTo(1L);
    }

    @Test
    void caminhoSequenceIncrementaContadorExistente() {
        when(consultaIdService.usaSequence(TipoDocumentoId.DOCINT)).thenReturn(true);
        ContadorSequencia contador = new ContadorSequencia(TipoDocumentoId.DOCINT, "01");
        contador.setValor(10L);
        when(contadorSequenciaRepository.buscarComLock(TipoDocumentoId.DOCINT, "01")).thenReturn(Optional.of(contador));

        long novoId = service.gerarProximoId(TipoDocumentoId.DOCINT, 1, "01");

        assertThat(novoId).isEqualTo(11L);
    }

    @Test
    void docintAbortaAoInvesDeReiniciarNoOverflow() {
        when(consultaIdService.usaSequence(TipoDocumentoId.DOCINT)).thenReturn(true);
        ContadorSequencia contador = new ContadorSequencia(TipoDocumentoId.DOCINT, "01");
        contador.setValor(TipoDocumentoId.DOCINT.getLimite());
        when(contadorSequenciaRepository.buscarComLock(TipoDocumentoId.DOCINT, "01")).thenReturn(Optional.of(contador));

        assertThatThrownBy(() -> service.gerarProximoId(TipoDocumentoId.DOCINT, 1, "01"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("estourada");
    }

    @Test
    void notaFiscalRotacionaSerieEZeraContadorLegadoAoAtingirOLimite() {
        when(consultaIdService.usaSequence(TipoDocumentoId.NOTAFISCAL)).thenReturn(false);
        parametro.setPnf(TipoDocumentoId.NOTAFISCAL.getLimite()); // valorAtual + 1 > limite
        when(rotacaoSerieService.proximaSerie("1")).thenReturn("2");

        long novoId = service.gerarProximoId(TipoDocumentoId.NOTAFISCAL, 1, "01");

        assertThat(parametro.getPserie()).isEqualTo("2");
        assertThat(parametro.getPserienfe()).isEqualTo("2");
        assertThat(novoId).isEqualTo(1L); // contador zerado e reincrementado
    }

    @Test
    void docNaoFiscalUsaCampoProprioDeSparamto() {
        when(consultaIdService.usaSequence(TipoDocumentoId.DOCNAOFISCAL)).thenReturn(false);
        parametro.setPnfDocNaoFiscal(3L);

        long novoId = service.gerarProximoId(TipoDocumentoId.DOCNAOFISCAL, 1, "01");

        assertThat(novoId).isEqualTo(4L);
        assertThat(parametro.getPnfDocNaoFiscal()).isEqualTo(4L);
    }

    @Test
    void movimentoFinanceiroUsaCampoProprioDeSparamto() {
        when(consultaIdService.usaSequence(TipoDocumentoId.MOVFIN_MF)).thenReturn(false);
        parametro.setPnfMovFinMf(7L);

        long novoId = service.gerarProximoId(TipoDocumentoId.MOVFIN_MF, 1, "01");

        assertThat(novoId).isEqualTo(8L);
    }

    @Test
    void filialSemParametroCadastradoLancaExcecao() {
        when(parametroFilialRepository.buscarComLock(1, "02")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.gerarProximoId(TipoDocumentoId.NFCE, 1, "02"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Avise o CPD");
    }
}
