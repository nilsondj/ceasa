const fs = require("fs");
const path = require("path");
const {
  Document, Packer, Paragraph, TextRun, HeadingLevel, Table, TableRow, TableCell,
  WidthType, ShadingType, BorderStyle, AlignmentType, TableOfContents, PageBreak,
  LevelFormat, convertInchesToTwip, VerticalAlign
} = require("docx");

const ROOT = "C:\\Users\\119447631\\fontesgan\\PROBLEMASEMELHORIAS\\gan2\\docs-claude";

const FILES = [
  { path: "00-visao-geral.md", kind: "md" },
  { path: "appendix/ressalvas-criticas.md", kind: "md" },
  { path: "data-model/01-fiscal-saida.md", kind: "md" },
  { path: "data-model/02-fiscal-entrada-edi-compras.md", kind: "md" },
  { path: "data-model/03-trocas-devolucoes-garantias.md", kind: "md" },
  { path: "data-model/04-estoque-movimentacao-wms.md", kind: "md" },
  { path: "data-model/05-catalogo-produtos-cadastros-tecnicos.md", kind: "md" },
  { path: "data-model/06-cadastros-cliente-fornecedor-geografia.md", kind: "md" },
  { path: "data-model/07-financeiro-receber-carne.md", kind: "md" },
  { path: "data-model/08-financeiro-boletos-pagar-ocorrencias.md", kind: "md" },
  { path: "data-model/09-vendas-comissoes-metas-pdv-tef.md", kind: "md" },
  { path: "data-model/10-precos-frete-parametros.md", kind: "md" },
  { path: "data-model/11-integracoes-externas-rh-diversos.md", kind: "md" },
  { path: "data-model/12-lista-casamento-e-residuais.md", kind: "md" },
  { path: "appendix/inventario_completo_work_areas.txt", kind: "txt", titleOverride: "Anexo B — Inventário Completo de Work Areas (Tabelas/Aliases Referenciados no Código)" },
];

// Anexo A is built from the 45 original legacy analysis docs, each parsed
// INDEPENDENTLY (fresh parser state per file). Concatenating them into one
// blob before parsing let an unclosed ``` fence in one file swallow the
// heading/table structure of every file that came after it.
const LEGACY_DIR = path.join(ROOT, "_build", "_normalized_legacy");
const legacyFiles = fs.existsSync(LEGACY_DIR)
  ? fs.readdirSync(LEGACY_DIR).filter((f) => f.toLowerCase().endsWith(".md")).sort()
  : [];

// ---------- Inline markdown -> TextRun[] ----------
function parseInline(text, baseOpts) {
  baseOpts = baseOpts || {};
  const runs = [];
  let i = 0;
  let buf = "";
  function flush(opts) {
    if (buf.length) {
      runs.push(new TextRun(Object.assign({ text: buf }, baseOpts, opts || {})));
      buf = "";
    }
  }
  while (i < text.length) {
    if (text.startsWith("**", i)) {
      const end = text.indexOf("**", i + 2);
      if (end !== -1) {
        flush();
        const inner = text.slice(i + 2, end);
        runs.push(new TextRun(Object.assign({ text: inner, bold: true }, baseOpts)));
        i = end + 2;
        continue;
      }
    }
    if (text[i] === "`") {
      const end = text.indexOf("`", i + 1);
      if (end !== -1) {
        flush();
        const inner = text.slice(i + 1, end);
        runs.push(new TextRun(Object.assign({ text: inner, font: "Consolas", color: "AD1457" }, baseOpts)));
        i = end + 1;
        continue;
      }
    }
    if (text[i] === "[") {
      const closeBracket = text.indexOf("]", i + 1);
      if (closeBracket !== -1 && text[closeBracket + 1] === "(") {
        const closeParen = text.indexOf(")", closeBracket + 2);
        if (closeParen !== -1) {
          flush();
          const label = text.slice(i + 1, closeBracket);
          runs.push(new TextRun(Object.assign({ text: label, italics: true, color: "1155CC" }, baseOpts)));
          i = closeParen + 1;
          continue;
        }
      }
    }
    buf += text[i];
    i++;
  }
  flush();
  if (runs.length === 0) runs.push(new TextRun(Object.assign({ text: "" }, baseOpts)));
  return runs;
}

function mono(text) {
  return new Paragraph({
    children: [new TextRun({ text: text.length ? text : " ", font: "Consolas", size: 17 })],
    shading: { type: ShadingType.CLEAR, fill: "F0F0F0" },
    spacing: { after: 0 },
  });
}

function cellText(text, opts) {
  return new TableCell({
    verticalAlign: VerticalAlign.TOP,
    margins: { top: 60, bottom: 60, left: 80, right: 80 },
    children: [new Paragraph({ children: parseInline(text, { size: 18 }) })],
    shading: opts && opts.header ? { type: ShadingType.CLEAR, fill: "1F4E78" } : undefined,
  });
}

function parseTableBlock(lines) {
  // lines: array of raw '|' delimited rows, first = header, second = separator, rest = body
  function splitRow(row) {
    let r = row.trim();
    if (r.startsWith("|")) r = r.slice(1);
    if (r.endsWith("|")) r = r.slice(0, -1);
    return r.split("|").map((c) => c.trim());
  }
  const header = splitRow(lines[0]);
  const bodyLines = lines.slice(2).filter((l) => l.trim().length > 0);
  const nCols = header.length;
  const colWidth = Math.floor(9026 / nCols);
  const rows = [];
  rows.push(
    new TableRow({
      tableHeader: true,
      children: header.map(
        (h) =>
          new TableCell({
            width: { size: colWidth, type: WidthType.DXA },
            shading: { type: ShadingType.CLEAR, fill: "1F4E78" },
            verticalAlign: VerticalAlign.CENTER,
            margins: { top: 60, bottom: 60, left: 80, right: 80 },
            children: [
              new Paragraph({
                children: [new TextRun({ text: h, bold: true, color: "FFFFFF", size: 18 })],
              }),
            ],
          })
      ),
    })
  );
  for (const bl of bodyLines) {
    const cells = splitRow(bl);
    while (cells.length < nCols) cells.push("");
    rows.push(
      new TableRow({
        children: cells.slice(0, nCols).map(
          (c) =>
            new TableCell({
              width: { size: colWidth, type: WidthType.DXA },
              verticalAlign: VerticalAlign.TOP,
              margins: { top: 50, bottom: 50, left: 80, right: 80 },
              children: [new Paragraph({ children: parseInline(c, { size: 17 }) })],
            })
        ),
      })
    );
  }
  return new Table({
    width: { size: 9026, type: WidthType.DXA },
    columnWidths: new Array(nCols).fill(colWidth),
    rows,
  });
}

function headingLevelFor(n) {
  return [null, HeadingLevel.HEADING_1, HeadingLevel.HEADING_2, HeadingLevel.HEADING_3, HeadingLevel.HEADING_4, HeadingLevel.HEADING_5][n] || HeadingLevel.HEADING_5;
}

function parseMarkdownToNodes(text, chapterTitleOverride) {
  const rawLines = text.replace(/\r\n/g, "\n").replace(/\r/g, "\n").split("\n");
  const nodes = [];
  let i = 0;
  let firstHeadingReplaced = false;

  function pushParagraphText(lines, opts) {
    const joined = lines.join(" ").trim();
    if (!joined.length) return;
    nodes.push(new Paragraph({ children: parseInline(joined, opts && opts.runOpts), spacing: { after: 160 } }));
  }

  while (i < rawLines.length) {
    let line = rawLines[i];

    // blank
    if (line.trim() === "") {
      i++;
      continue;
    }

    // fenced code block
    const fence = line.match(/^\s{0,3}```(\w*)/);
    if (fence) {
      const lang = fence[1];
      const codeLines = [];
      i++;
      while (i < rawLines.length && !rawLines[i].match(/^\s{0,3}```\s*$/)) {
        codeLines.push(rawLines[i]);
        i++;
      }
      i++; // skip closing fence
      if (lang) {
        nodes.push(
          new Paragraph({
            children: [new TextRun({ text: `[bloco de código: ${lang}]`, italics: true, size: 16, color: "808080" })],
            spacing: { before: 80, after: 20 },
          })
        );
      }
      for (const cl of codeLines) nodes.push(mono(cl));
      nodes.push(new Paragraph({ text: "", spacing: { after: 120 } }));
      continue;
    }

    // heading
    const h = line.match(/^\s{0,3}(#{1,4})\s+(.*)$/);
    if (h) {
      let level = h[1].length;
      let txt = h[2].trim();
      if (!firstHeadingReplaced && chapterTitleOverride) {
        txt = chapterTitleOverride;
        firstHeadingReplaced = true;
      }
      nodes.push(
        new Paragraph({
          heading: headingLevelFor(level),
          children: parseInline(txt),
          spacing: { before: level === 1 ? 0 : 240, after: 120 },
        })
      );
      i++;
      continue;
    }

    // table block
    if (line.trim().startsWith("|")) {
      const tblLines = [];
      while (i < rawLines.length && rawLines[i].trim().startsWith("|")) {
        tblLines.push(rawLines[i]);
        i++;
      }
      if (tblLines.length >= 2 && /^\|?\s*:?-{2,}/.test(tblLines[1])) {
        nodes.push(parseTableBlock(tblLines));
        nodes.push(new Paragraph({ text: "", spacing: { after: 160 } }));
        continue;
      } else {
        // not a real table (e.g. single row starting with |) - treat as paragraph
        pushParagraphText(tblLines);
        continue;
      }
    }

    // horizontal rule
    if (/^(-{3,}|\*{3,})\s*$/.test(line.trim())) {
      nodes.push(
        new Paragraph({
          text: "",
          border: { bottom: { color: "999999", space: 4, style: BorderStyle.SINGLE, size: 6 } },
          spacing: { before: 120, after: 200 },
        })
      );
      i++;
      continue;
    }

    // blockquote block
    if (line.trim().startsWith(">")) {
      const qLines = [];
      while (i < rawLines.length && (rawLines[i].trim().startsWith(">") || rawLines[i].trim() === "")) {
        if (rawLines[i].trim() === "") {
          if (i + 1 < rawLines.length && rawLines[i + 1].trim().startsWith(">")) {
            qLines.push("");
            i++;
            continue;
          } else break;
        }
        qLines.push(rawLines[i].replace(/^\s*>\s?/, ""));
        i++;
      }
      // Group consecutive non-blank quote lines into single logical paragraphs
      // before inline-parsing, so **bold**/`code` spans that wrap across
      // source lines are still recognized correctly.
      let qBuf = [];
      function flushQuoteParagraph() {
        if (qBuf.length) {
          nodes.push(
            new Paragraph({
              indent: { left: convertInchesToTwip(0.3) },
              border: { left: { color: "1F4E78", space: 8, style: BorderStyle.SINGLE, size: 18 } },
              children: parseInline(qBuf.join(" "), { italics: true, color: "444444" }),
              spacing: { after: 40 },
            })
          );
          qBuf = [];
        }
      }
      function isQuoteContinuation(l) {
        if (l.trim() === "") return false;
        if (/^\s*\d+\.\s+/.test(l)) return false;
        if (/^\s*[-*]\s+/.test(l)) return false;
        return true;
      }
      let qi = 0;
      while (qi < qLines.length) {
        const ql = qLines[qi];
        if (ql.trim() === "") {
          flushQuoteParagraph();
          nodes.push(new Paragraph({ text: "", spacing: { after: 40 } }));
          qi++;
        } else if (/^\s*\d+\.\s+/.test(ql) || /^\s*[-*]\s+/.test(ql)) {
          // list-like line inside a blockquote: flush prior text, then absorb
          // any wrapped continuation lines into this same list-item paragraph.
          flushQuoteParagraph();
          const itemParts = [ql.trim()];
          qi++;
          while (qi < qLines.length && isQuoteContinuation(qLines[qi])) {
            itemParts.push(qLines[qi].trim());
            qi++;
          }
          nodes.push(
            new Paragraph({
              indent: { left: convertInchesToTwip(0.3) },
              border: { left: { color: "1F4E78", space: 8, style: BorderStyle.SINGLE, size: 18 } },
              children: parseInline(itemParts.join(" "), { italics: true, color: "444444" }),
              spacing: { after: 20 },
            })
          );
        } else {
          qBuf.push(ql.trim());
          qi++;
        }
      }
      flushQuoteParagraph();
      nodes.push(new Paragraph({ text: "", spacing: { after: 100 } }));
      continue;
    }

    // Continuation lines belong to the same list item (wrapped text) when
    // they are non-blank and don't start a new structural element.
    function isContinuation(l) {
      if (l.trim() === "") return false;
      if (/^\s{0,3}#{1,4}\s+/.test(l)) return false;
      if (l.trim().startsWith("|")) return false;
      if (l.trim().startsWith(">")) return false;
      if (/^\s{0,3}```/.test(l)) return false;
      if (/^(-{3,}|\*{3,})\s*$/.test(l.trim())) return false;
      if (/^\s*[-*]\s+/.test(l)) return false;
      if (/^\s*\d+\.\s+/.test(l)) return false;
      return true;
    }

    // numbered list item
    const numMatch = line.match(/^(\s*)(\d+)\.\s+(.*)$/);
    if (numMatch) {
      const indentLevel = numMatch[1].length >= 3 ? 1 : 0;
      const itemLines = [numMatch[3]];
      i++;
      while (i < rawLines.length && isContinuation(rawLines[i])) {
        itemLines.push(rawLines[i].trim());
        i++;
      }
      nodes.push(
        new Paragraph({
          numbering: { reference: "numbered-list", level: indentLevel },
          children: parseInline(itemLines.join(" ")),
          spacing: { after: 60 },
        })
      );
      continue;
    }

    // bullet list item
    const bulletMatch = line.match(/^(\s*)[-*]\s+(.*)$/);
    if (bulletMatch) {
      const indentLevel = bulletMatch[1].length >= 2 ? 1 : 0;
      const itemLines = [bulletMatch[2]];
      i++;
      while (i < rawLines.length && isContinuation(rawLines[i])) {
        itemLines.push(rawLines[i].trim());
        i++;
      }
      nodes.push(
        new Paragraph({
          numbering: { reference: "bullet-list", level: indentLevel },
          children: parseInline(itemLines.join(" ")),
          spacing: { after: 60 },
        })
      );
      continue;
    }

    // default paragraph: accumulate until blank/structural line
    const paraLines = [line];
    i++;
    while (
      i < rawLines.length &&
      rawLines[i].trim() !== "" &&
      !rawLines[i].match(/^\s{0,3}#{1,4}\s+/) &&
      !rawLines[i].trim().startsWith("|") &&
      !rawLines[i].trim().startsWith(">") &&
      !rawLines[i].match(/^\s{0,3}```/) &&
      !rawLines[i].match(/^\s*[-*]\s+/) &&
      !rawLines[i].match(/^\s*\d+\.\s+/) &&
      !/^(-{3,}|\*{3,})\s*$/.test(rawLines[i].trim())
    ) {
      paraLines.push(rawLines[i]);
      i++;
    }
    pushParagraphText(paraLines);
  }

  return nodes;
}

function parseTxtInventoryToNodes(text, title) {
  const nodes = [];
  nodes.push(new Paragraph({ heading: HeadingLevel.HEADING_1, children: [new TextRun({ text: title })], spacing: { after: 160 } }));
  nodes.push(
    new Paragraph({
      children: [
        new TextRun({
          text:
            "Lista completa de work areas (aliases de tabela) referenciadas no código-fonte via 'ALIAS->CAMPO', " +
            "com a contagem de ocorrências em todos os arquivos .prg da raiz do projeto. As ~194 primeiras entradas " +
            "(maior uso) foram documentadas em detalhe nos capítulos anteriores; as demais ficam como inventário de " +
            "referência para fases futuras.",
          italics: true,
        }),
      ],
      spacing: { after: 200 },
    })
  );
  const lines = text.replace(/\r\n/g, "\n").split("\n").filter((l) => l.trim().length > 0);
  const BATCH = 45;
  for (let start = 0; start < lines.length; start += BATCH) {
    const chunk = lines.slice(start, start + BATCH);
    const runs = [];
    chunk.forEach((l, idx) => {
      runs.push(new TextRun({ text: l.trim(), font: "Consolas", size: 16 }));
      if (idx < chunk.length - 1) runs.push(new TextRun({ text: "", break: 1 }));
    });
    nodes.push(
      new Paragraph({
        children: runs,
        shading: { type: ShadingType.CLEAR, fill: "F5F5F5" },
        spacing: { after: 40 },
      })
    );
  }
  return nodes;
}

// ---------- Build document ----------
function build() {
  const children = [];

  // Cover page
  children.push(
    new Paragraph({ text: "", spacing: { before: 2000 } }),
    new Paragraph({
      alignment: AlignmentType.CENTER,
      children: [new TextRun({ text: "Sistema GAN", bold: true, size: 64, color: "1F4E78" })],
      spacing: { after: 200 },
    }),
    new Paragraph({
      alignment: AlignmentType.CENTER,
      children: [new TextRun({ text: "Documentação Técnica de Engenharia Reversa", size: 32, color: "444444" })],
      spacing: { after: 100 },
    }),
    new Paragraph({
      alignment: AlignmentType.CENTER,
      children: [new TextRun({ text: "Modelo de Dados, Arquitetura e Ressalvas Críticas", size: 24, italics: true, color: "666666" })],
      spacing: { after: 600 },
    }),
    new Paragraph({
      alignment: AlignmentType.CENTER,
      children: [new TextRun({ text: "Fast Shop S.A. — ERP GAN (xHarbour/Harbour + Oracle, AIX)", size: 22, color: "444444" })],
      spacing: { after: 100 },
    }),
    new Paragraph({
      alignment: AlignmentType.CENTER,
      children: [new TextRun({ text: "Gerado a partir do conteúdo de docs-claude/", size: 20, italics: true, color: "888888" })],
      spacing: { after: 40 },
    }),
    new Paragraph({
      alignment: AlignmentType.CENTER,
      children: [new TextRun({ text: new Date().toISOString().slice(0, 10), size: 20, color: "888888" })],
    }),
    new Paragraph({ children: [new PageBreak()] })
  );

  // TOC
  children.push(
    new Paragraph({ heading: HeadingLevel.HEADING_1, children: [new TextRun({ text: "Sumário" })] }),
    new TableOfContents("Sumário", { hyperlink: true, headingStyleRange: "1-5" }),
    new Paragraph({ children: [new PageBreak()] })
  );

  for (const f of FILES) {
    const fullPath = path.join(ROOT, f.path);
    if (!fs.existsSync(fullPath)) {
      console.error("AVISO: arquivo não encontrado, pulando:", fullPath);
      continue;
    }
    const text = fs.readFileSync(fullPath, "utf-8");
    let nodes;
    if (f.kind === "txt") {
      nodes = parseTxtInventoryToNodes(text, f.titleOverride);
    } else {
      nodes = parseMarkdownToNodes(text, f.titleOverride);
    }
    children.push(...nodes);
    children.push(new Paragraph({ children: [new PageBreak()] }));
  }

  // Anexo A: each of the 45 original legacy analysis docs, parsed separately.
  if (legacyFiles.length) {
    children.push(
      new Paragraph({ heading: HeadingLevel.HEADING_1, children: [new TextRun({ text: "Anexo A — Consolidado de Análises Técnicas Legadas" })], spacing: { after: 120 } }),
      new Paragraph({
        children: [
          new TextRun({
            text:
              `Reúne, na íntegra, os ${legacyFiles.length} documentos de análise técnica produzidos antes desta rodada de ` +
              "engenharia reversa (validações de produção, correções de bugs, mapeamentos de tabelas). Cada um foi mantido " +
              "como seção independente, na formatação original, e usado como fonte primária pelos capítulos anteriores " +
              "sempre que disponível para a tabela em questão.",
            italics: true,
          }),
        ],
        spacing: { after: 240 },
      })
    );
    for (const fname of legacyFiles) {
      const text = fs.readFileSync(path.join(LEGACY_DIR, fname), "utf-8");
      children.push(
        new Paragraph({
          heading: HeadingLevel.HEADING_2,
          children: [new TextRun({ text: fname, font: "Consolas" })],
          spacing: { before: 200, after: 120 },
          border: { bottom: { color: "1F4E78", space: 4, style: BorderStyle.SINGLE, size: 8 } },
        })
      );
      // Parsed at Heading3+ internally: shift its own '#'/'##' headings down by
      // wrapping — simplest is to just let its natural heading levels render;
      // most legacy docs start their own numbering at '#', which maps to
      // Heading1 like a new chapter. That's acceptable for a reference annex.
      const legacyNodes = parseMarkdownToNodes(text, null);
      children.push(...legacyNodes);
      children.push(new Paragraph({ text: "", spacing: { after: 200 } }));
    }
    children.push(new Paragraph({ children: [new PageBreak()] }));
  }

  const doc = new Document({
    creator: "Claude",
    title: "Sistema GAN — Documentação Técnica",
    styles: {
      default: {
        document: { run: { font: "Calibri", size: 21 } },
      },
      paragraphStyles: [
        { id: "Heading1", name: "Heading 1", basedOn: "Normal", next: "Normal", quickFormat: true, run: { size: 32, bold: true, color: "1F4E78" }, paragraph: { spacing: { before: 360, after: 160 }, keepNext: true } },
        { id: "Heading2", name: "Heading 2", basedOn: "Normal", next: "Normal", quickFormat: true, run: { size: 26, bold: true, color: "1F4E78" }, paragraph: { spacing: { before: 280, after: 140 }, keepNext: true } },
        { id: "Heading3", name: "Heading 3", basedOn: "Normal", next: "Normal", quickFormat: true, run: { size: 23, bold: true, color: "2E75B6" }, paragraph: { spacing: { before: 220, after: 100 }, keepNext: true } },
        { id: "Heading4", name: "Heading 4", basedOn: "Normal", next: "Normal", quickFormat: true, run: { size: 21, bold: true, italics: true, color: "2E75B6" }, paragraph: { spacing: { before: 160, after: 80 }, keepNext: true } },
      ],
    },
    numbering: {
      config: [
        {
          reference: "bullet-list",
          levels: [
            { level: 0, format: LevelFormat.BULLET, text: "•", alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 360, hanging: 200 } } } },
            { level: 1, format: LevelFormat.BULLET, text: "◦", alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 720, hanging: 200 } } } },
          ],
        },
        {
          reference: "numbered-list",
          levels: [
            { level: 0, format: LevelFormat.DECIMAL, text: "%1.", alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 360, hanging: 260 } } } },
            { level: 1, format: LevelFormat.LOWER_LETTER, text: "%2.", alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 720, hanging: 260 } } } },
          ],
        },
      ],
    },
    sections: [
      {
        properties: {},
        children,
      },
    ],
  });

  const outPath = path.join(ROOT, "_build", "GAN_Documentacao_Tecnica.docx");
  return Packer.toBuffer(doc).then((buf) => {
    fs.writeFileSync(outPath, buf);
    console.log("OK ->", outPath, `(${(buf.length / 1024 / 1024).toFixed(2)} MB)`);
  });
}

build().catch((e) => {
  console.error("ERRO:", e);
  process.exit(1);
});
