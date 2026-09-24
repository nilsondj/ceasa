package br.com.fastshop.gan.rh.ponto.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.rh.ponto.domain.LinhaMarcacaoImportada;
import br.com.fastshop.gan.rh.ponto.domain.Marcacao;
import br.com.fastshop.gan.rh.ponto.repository.MarcacaoRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida o núcleo de {@code TAC_ImportarPonto}: chave exata ignora, janela de descarte, exclusão. */
class ImportacaoMarcacaoServiceTest {

    private static final LocalDate DATA = LocalDate.of(2026, 9, 24);

    private MarcacaoRepository repository;
    private ImportacaoMarcacaoService service;

    @BeforeEach
    void setUp() {
        repository = mock(MarcacaoRepository.class);
        service = new ImportacaoMarcacaoService(repository);
    }

    @Test
    void insercaoComChaveExataJaExistenteEIgnorada() {
        when(repository.findByCrachaAndDataAndHoraAndTipo("123", DATA, 480, "E"))
                .thenReturn(Optional.of(new Marcacao("123", DATA, 480, "E")));

        service.processar(new LinhaMarcacaoImportada("I", "123", DATA, 480, "E"), 900);

        verify(repository, times(0)).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void insercaoSemMarcacaoProximaNaoEDescartada() {
        when(repository.findByCrachaAndDataAndHoraAndTipo("123", DATA, 480, "E")).thenReturn(Optional.empty());
        when(repository.findByCrachaAndData("123", DATA)).thenReturn(List.of());

        service.processar(new LinhaMarcacaoImportada("I", "123", DATA, 480, "E"), 900);

        var captor = org.mockito.ArgumentCaptor.forClass(Marcacao.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().isDescartada()).isFalse();
    }

    @Test
    void insercaoComMarcacaoProximaDentroDaJanelaEDescartadaMasGravada() {
        when(repository.findByCrachaAndDataAndHoraAndTipo("123", DATA, 490, "E")).thenReturn(Optional.empty());
        when(repository.findByCrachaAndData("123", DATA)).thenReturn(List.of(new Marcacao("123", DATA, 480, "E")));

        // janela de 900s = 15 min; 490-480 = 10 min < 15 min -> descartada
        service.processar(new LinhaMarcacaoImportada("I", "123", DATA, 490, "E"), 900);

        var captor = org.mockito.ArgumentCaptor.forClass(Marcacao.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().isDescartada()).isTrue();
    }

    @Test
    void insercaoComMarcacaoDistanteForaDaJanelaNaoEDescartada() {
        when(repository.findByCrachaAndDataAndHoraAndTipo("123", DATA, 520, "E")).thenReturn(Optional.empty());
        when(repository.findByCrachaAndData("123", DATA)).thenReturn(List.of(new Marcacao("123", DATA, 480, "E")));

        // 520-480 = 40 min >= 15 min -> nao descartada
        service.processar(new LinhaMarcacaoImportada("I", "123", DATA, 520, "E"), 900);

        var captor = org.mockito.ArgumentCaptor.forClass(Marcacao.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().isDescartada()).isFalse();
    }

    @Test
    void exclusaoComChaveExataApagaRegistro() {
        Marcacao existente = new Marcacao("123", DATA, 480, "E");
        when(repository.findByCrachaAndDataAndHoraAndTipo("123", DATA, 480, "E")).thenReturn(Optional.of(existente));

        service.processar(new LinhaMarcacaoImportada("D", "123", DATA, 480, "E"), 900);

        verify(repository).delete(existente);
    }

    @Test
    void exclusaoSemChaveExataNaoFazNada() {
        when(repository.findByCrachaAndDataAndHoraAndTipo("123", DATA, 480, "E")).thenReturn(Optional.empty());

        service.processar(new LinhaMarcacaoImportada("D", "123", DATA, 480, "E"), 900);

        verify(repository, times(0)).delete(org.mockito.ArgumentMatchers.any());
    }
}
