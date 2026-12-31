# AGENTS.md

Instruções para qualquer agente de código (Claude Code, Antigravity/Gemini, Codex etc.). `CLAUDE.md` e `GEMINI.md` só apontam para este arquivo.

Frostnap: app Android livre que congela apps por perfil e põe o celular em Doze ao apagar a tela, em uma sequência só.

Responda em **português do Brasil**. O idioma de cada arquivo está em "Idiomas do repositório".

Se existir um `AGENTS.local.md` na raiz, leia-o também: ele guarda o que é só do computador e dos aparelhos do dono, e fica fora do git.

**Este repositório é público.** Nada de dado pessoal, caminho do computador, modelo do aparelho do dono ou segredo em arquivo, commit, issue ou PR. Do dono, só o nome e o perfil do GitHub aparecem, nos créditos.

Este arquivo tem a parte **Comum** (vale para tudo) e as partes específicas: **Android**.

---

# Parte 1: Comum

**Fonte da verdade:** a revisão em andamento, **`REVISAO-1.md`** (na raiz). Leia-a inteira no início de toda sessão. As outras revisões ficam como registro; quando uma revisão nova muda uma decisão, vale a seção 2 dela. Este arquivo diz **como** trabalhar; a revisão diz **o quê** fazer. Ao fechar uma revisão, troque aqui a revisão em andamento pela seguinte.

Revisões do projeto:

- `REVISAO-1.md`: Congelar por perfil, dormir ao apagar a tela e atualizar com um toque (a menor versão que já substitui o Hail e o EnforceDoze no dia a dia)
- `REVISAO-2.md`: Doze completo e mudança sem perder nada (trazer o resto do EnforceDoze e importar os dados dos dois apps)
- `REVISAO-3.md`: Pronto para outras pessoas (root, Dhizuku, primeiro uso guiado e publicação no F-Droid)

## Como planejar uma revisão

Regras do usuário para quem modela uma revisão nova com ele (e para quem atualiza a revisão em andamento):

- **Etapas em fatias, não em camadas.** Cada etapa entrega uma função que funciona de ponta a ponta (dados → lógica → tela) e que dá para usar ao fim dela. Nada de "o banco numa etapa, a lógica na outra, a tela na terceira": exemplo, "salvar e listar o primeiro item, inteiro" em vez de "todo o banco" e, duas etapas depois, "a tela que o usa". Por quê: os problemas de encaixe aparecem na própria etapa, e o que ficou pronto já funciona se a revisão parar no meio.
- **Revisão enxuta.** A `REVISAO-N.md` guarda só as decisões em vigor (seção 2) e as etapas que faltam. Ao fechar uma etapa, o detalhe dela sai da revisão e fica uma linha ("Etapa N: concluída, ver `docs/progresso.md`"); o registro vive só no `progresso.md`. Decisão que muda é **substituída no lugar**, não riscada; o histórico da mudança (data, motivo) fica no `progresso.md`. Por quê: todo agente lê a revisão inteira no início de cada sessão; texto velho gasta tokens e leva a seguir o que já mudou.
- **Riscos primeiro.** Toda revisão tem a seção **"Riscos e o que provar primeiro"** (5a): cada risco com a prova barata e automática que o confirma ou derruba. Cada etapa começa pelas provas dos riscos dela, antes de construir em cima da suposição.

## Como iniciar uma etapa

O usuário começa cada sessão com uma mensagem como `iniciar etapa N da revisão R`. Ao receber isso:

1. **Leia** a `REVISAO-R.md` inteira e o `docs/progresso.md`. **Comece pelas provas dos riscos** da etapa.
2. **Verifique a etapa anterior antes de qualquer outra coisa** (na Etapa 1 de uma revisão, a última etapa da revisão anterior; na Etapa 1 da Revisão 1 não há anterior).
   - Percorra cada item do "Pronto quando" da etapa anterior.
   - Itens que você consegue checar (build, testes, arquivos, scripts): rode e confira de verdade.
   - Itens marcados **[USUÁRIO]**: confira se `docs/progresso.md` registra a confirmação dele. Se não registrar, avise e peça no momento certo (ver "Participação do usuário").
   - Se algo estiver pendente ou quebrado: avise, liste o que falta e **resolva isso primeiro**, antes de começar a nova etapa.
3. **Monte a lista de tarefas** da etapa a partir de "O que fazer" e mostre em poucas linhas. Não espere aprovação para tarefas óbvias; pergunte só quando faltar algo que só o usuário tem (chave de API, ação num aparelho, escolha).
4. **Execute** a etapa.
5. **Feche a etapa:**
   - Rode tudo o que dá para checar sozinho (testes, build, `bun run secrets:check`).
   - Atualize `docs/progresso.md` (formato abaixo).
   - **Enxugue a revisão:** troque o detalhe da etapa fechada por uma linha apontando para o `progresso.md`, e substitua no lugar as decisões que mudaram.
   - Termine com um resumo curto: o que foi feito, o que ficou pendente e a próxima mensagem a mandar (`iniciar etapa N+1 da revisão R`).

Se o usuário pedir algo que não está na revisão, faça se for pequeno e coerente com as decisões; se mudar uma decisão da seção 2, confirme antes e registre a mudança em `docs/progresso.md`. Ideias que caibam melhor numa revisão futura: confirme antes de movê-las para a lista "Para a Revisão seguinte".

### Participação do usuário

- **O usuário testa uma vez, no fim da revisão**, de uma vez, para refinar ao gosto dele. Nas etapas, o agente confere tudo o que dá sozinho (build, testes, logs, prints) e **não pede conferências no meio**. Os itens **[USUÁRIO]** do "Pronto quando" ficam para o fechamento da revisão.
- No meio da revisão, peça só o que é dele: chaves, decisões e ações que só ele pode fazer. Mensagens curtas, com o resultado primeiro.
- **No computador, o agente não instala nada nem muda o sistema sozinho:** pacotes, serviços e configurações do sistema pedem o ok do usuário. Mande a lista do que instalar e espere.
- **[CI]**: conferido no CI do GitHub, em emulador, com o link da execução que comprova.

## `docs/progresso.md`

O `docs/progresso.md` é o da revisão em andamento. **No início da Etapa 1 de cada revisão nova**, renomeie o anterior para `docs/progresso-r<N>.md` e comece um novo. Mantenha sempre atualizado:

```markdown
# Progresso da Revisão R

## Etapa 1: <status: não iniciada | em andamento | concluída | concluída com pendências>
- [x] item do "Pronto quando" (como foi verificado)
- [ ] item pendente (motivo)

### Decisões e desvios
- AAAA-MM-DD: <decisão, motivo>

## Para a Revisão R+1
- ...
```

## Regras de trabalho

- **Respeite as decisões fechadas** da seção 2 da revisão em andamento (e das anteriores, no que a nova não mudou). Vai mudar uma decisão: confirme com o usuário antes e registre em `docs/progresso.md`.
- **Confirme APIs e bibliotecas na documentação oficial** antes de implementar. Endpoints e versões nas revisões são um ponto de partida, não uma garantia. Use o **Context7 (MCP)** como primeira fonte, se estiver configurado; senão, a documentação oficial na web.
- **Metas verificáveis:** respeite a seção 5 da revisão em andamento e meça antes de dizer que cumpriu.
- **Segredos:** todas as chaves ficam só em `config.local.json` na raiz (fora do git; o modelo sem valores é `config.local.example.json`). Nunca commitar, nunca logar. Peça a chave ao usuário só quando a etapa precisar dela. `bun run secrets:check` procura os valores do `config.local.json` em tudo o que o git vai versionar; os hooks `pre-commit` e `pre-push` já o rodam (`bun run hooks:install` instala, em cada clone novo). A chave de assinatura só existe com o usuário e nos segredos do ambiente `release` do GitHub.
- **Testes:** a lógica pura (regras, conversões, cálculos, validações) tem teste unitário. Rode `bun test` (e os outros comandos de teste da tabela abaixo) antes de fechar qualquer etapa.
- **Bugs: red first.** Achou um bug ou algo falhando: **primeiro** escreva o teste que reproduz aquela condição e rode-o para vê-lo **falhar**; **depois** corrija o código e rode o mesmo teste até **passar**. Nunca corrija primeiro e teste depois. O relatório mostra as duas rodadas: a vermelha (a saída da falha) e a verde.
- **Fluxo do git:** cada etapa tem o seu branch (`stage/r1-e2-profiles`, `fix/...`, `docs/...`) e termina em um PR para a `main`. O pedido para iniciar uma etapa já autoriza commits, push do branch e abertura do PR. **O merge, as tags e as releases são do usuário.** Nada de push direto na `main`.
- **Só o dono mantém o projeto.** Por enquanto não entram contribuições de código de fora: PRs são só do dono, e o público participa pelas issues (problemas) e pelas Discussions (dúvidas e ideias). Não convide ninguém a mandar PR em texto nenhum.
- **Commits:** pequenos, um assunto por commit, em inglês, no formato Conventional Commits (`feat: freeze a single app`). O hook `commit-msg` e o CI recusam o que fugir do formato. Antes de todo commit e push, os hooks rodam `bun run secrets:check`.
- **PR pronto** é PR com o check `gate` verde, `CHANGELOG.md` atualizado e a tabela do comentário sem teste instável sem explicação.
- **Processos longos** (servidores, logs, testes que prendem um aparelho): sempre com limite de tempo, conferidos a cada 30 a 60 s e encerrados no fim.
- **Subagentes para economizar tokens (com equilíbrio), se a ferramenta os tiver:**
  - **Modelo mais barato** (no Claude Code, `haiku`; no Gemini, um Flash) para tarefas mecânicas: rodar comandos e resumir a saída, buscas, gerar arquivos a partir de um modelo pronto, preencher tabelas.
  - **Modelo intermediário** (no Claude Code, `sonnet`) para tarefas repetitivas que pedem algum julgamento: escrever testes para funções já escritas, documentação a partir de um roteiro.
  - **Agente principal:** decisões de arquitetura, integração entre partes, depuração difícil e tudo o que toca a seção 2 das revisões.
  - **Testes e medidas longos rodam em subagentes** (Haiku de preferência; Sonnet quando o teste pede julgamento). O briefing traz o comando, o limite de tempo, de quanto em quanto tempo conferir (30 a 60 s), o que é passar ou falhar, o que devolver (resumo curto com os números e as linhas de erro como vieram) e a ordem de parar tudo o que subiu. O agente principal fica com a causa, a correção e as decisões, e devolve o teste ao subagente depois da correção (as rodadas vermelha e verde do red first também).
  - Cada subagente recebe um briefing completo (objetivo, arquivos, restrições, critério de pronto). O agente principal continua **responsável pela qualidade**: avalia o resultado (relatório, diff, testes rodando) e não refaz o trabalho; se não passar, devolve com o que corrigir ou, se for mais barato, corrige ele mesmo.
- **Idiomas do repositório:** código, comentários, commits, issues, PRs, `README.md` e as páginas de `docs/` em inglês. Revisões, `AGENTS.md`, `PRODUCT.md` e `docs/progresso.md` em português.
- **Testes com emulador rodam no CI do GitHub**, em todas as versões do Android de 31 a 37. No computador, só build e testes unitários; emulador local, apenas para investigar uma falha que o CI não explica, com nome `frostnap-*`, um de cada vez, no máximo 10 min, e apagado no fim.
- **Toda função nova entra na matriz:** a etapa só fecha com testes de ponta a ponta da função no `ci.yml` e o teste de resistência dela no `nightly.yml`.
- **Teste instável não é detalhe.** O CI repete uma vez o teste que falhou e o marca como instável no comentário do PR. Ache a causa; não aumente o tempo de espera às cegas.
- **Notificar falha de terceiros em particular.** Problema de segurança achado em outro projeto não vai para arquivo, commit, issue ou PR deste repositório.

## Ambiente

- Scripts do projeto são scripts do `package.json` rodados com o **Bun** (`bun run`), não scripts bash. Gerenciador de pacotes JavaScript: Bun (`bun install`, `bun add`, lockfile `bun.lock`); nada de npm, npx, yarn ou pnpm.
- Android: Java 21, `ANDROID_HOME` apontando para o SDK, Gradle sempre pelo `./gradlew`.
- Em um clone novo: `bun install` e `bun run hooks:install`.

## Comandos comuns

| Comando | O que faz |
|---|---|
| `bun test` | testes unitários dos scripts |
| `bun run typecheck` | tipos dos scripts |
| `./gradlew :core:check` | testes das regras, com cobertura mínima de 90% |
| `./gradlew :app:testDebugUnitTest` | testes do app que não precisam de aparelho |
| `./gradlew ktlintCheck :app:lintRelease` | formato do código e lint (`ktlintFormat` corrige o formato) |
| `./gradlew :app:assemblePreview :e2e:assemblePreview` | o APK minificado de teste e o APK dos testes de ponta a ponta |
| `gh workflow run release.yml --ref <branch>` | ensaio de release, sem publicar |
| `bun run hooks:install` | instala os hooks do git (uma vez em cada clone) |
| `bun run secrets:check` | procura segredos em todos os arquivos que o git vai versionar |

### IDs do Context7

| Biblioteca | ID |
|---|---|
| Shizuku API | `/rikkaapps/shizuku-api` |
| Android Developers | `/websites/developer_android` |
| Material 3 para Compose | `/websites/composables_jetpack-compose_androidx_compose_material3_material3` |
| GitHub Actions | `/websites/github_en_actions` |

## Mapa do projeto

- `REVISAO-1.md` a `REVISAO-3.md`: escopo, decisões e etapas de cada revisão.
- `AGENTS.md`: este arquivo (`CLAUDE.md` e `GEMINI.md` apontam para ele).
- `docs/progresso.md`: o registro da revisão em andamento.
- `config.local.json` (fora do git) e `config.local.example.json` (o modelo, sem valores).
- `PRODUCT.md`: quem usa o produto e para quê.
- `tools/`: scripts em Bun. `lib/` tem a lógica com testes; `ci/` é o que os workflows usam.
- `.github/`: workflows, formulários de issue, modelo de PR.
- `core/`, `app/`, `e2e/`: regras, app e testes de ponta a ponta (ver `docs/architecture.md`).
- `docs/`: documentação pública, em inglês (`docs/progresso.md` é o registro interno).
- `docs/testing.md` e `docs/releasing.md`: como o CI testa e como se lança uma versão.
- `docs/origin.md`: o que vem do Hail e do EnforceDoze, e o que muda em relação a eles.
- `LICENSE` e `NOTICE`: GPL-3.0 e os créditos.

---

# Parte 2: Android

## Aparelhos

- **Celular do dono:** é onde ele testa no fecho de cada revisão. O agente nunca instala nada nele sem ele pedir.
- **Emuladores:** os do CI. Um emulador local que não se chame `frostnap-*` é de outro projeto: não abrir, não alterar, não apagar.

## Stack

- Kotlin, Jetpack Compose e Material 3 com cores dinâmicas. Android mínimo 31, alvo 36.
- `:core` é Kotlin puro (JVM), sem nenhuma classe do Android: perfis, registro de congelados, leitura do estado do Doze, janela de atualização. Toda regra mora aqui e tem teste.
- `:app` é o que toca no Android: telas, serviço, notificações e o `UserService` do Shizuku.
- Dados em DataStore com JSON tipado. Sem banco e sem framework de injeção.
- Pacote: `io.github.apollodaniel.frostnap`.

## Regras do Android

- **Nunca congelar** o próprio Frostnap, o Shizuku, o launcher, o teclado, o telefone nem pacotes essenciais do sistema. A lista vive no `:core` e tem teste.
- **Só se desfaz o que está no registro.** O app nunca reativa um app que ele não congelou, nem religa algo que o usuário já tinha desligado.
- **Uma fila só** para os comandos privilegiados, em ordem e com resposta aguardada. Nada de uma thread por comando.
- **Sem texto montado para o shell** quando existir a chamada de sistema equivalente. Quando não existir, nome de pacote passa pelo validador do `:core` antes.
- **Shizuku por `UserService`.** O `newProcess` está previsto para sair na API 14.
- **Sem permissão de internet, sem rastreador e sem biblioteca proprietária.**
- Textos da interface em inglês (`values`) e português do Brasil (`values-pt-rBR`), sempre os dois.
- Código portado do Hail ou do EnforceDoze: registrar em `docs/origin.md` e manter o crédito do `NOTICE`.
