package br.com.fastshop.gan.normativos.web.dto;

import br.com.fastshop.gan.normativos.domain.EstagioNorma;
import br.com.fastshop.gan.normativos.domain.NormaInterna;
import br.com.fastshop.gan.normativos.domain.SlotAprovador;
import br.com.fastshop.gan.normativos.domain.TipoNorma;
import java.time.LocalDate;
import java.util.List;

public record NormaResponse(
        Long id,
        TipoNorma tipo,
        String titulo,
        String autor,
        int versao,
        EstagioNorma estagio,
        LocalDate dataVigencia,
        LocalDate dataDivulgacao,
        List<SlotAprovador> aprovadores
) {
    public static NormaResponse de(NormaInterna norma) {
        return new NormaResponse(norma.getId(), norma.getTipo(), norma.getTitulo(), norma.getAutor(),
                norma.getVersao(), norma.getEstagio(), norma.getDataVigencia(), norma.getDataDivulgacao(),
                norma.getAprovadores());
    }
}
