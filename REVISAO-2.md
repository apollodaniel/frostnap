# Revisão 2: Doze completo e mudança sem perder nada

> Quem usa: quem já usa o Frostnap 0.1 e quem vem do Hail ou do EnforceDoze.
> Planejada com o usuário em 2026-12-31. O agente fez as perguntas e as sugestões; as escolhas são do usuário.
> As revisões anteriores ficam como registro. As decisões da seção 2 delas continuam valendo, salvo o que a seção 2 abaixo muda.
> Esta revisão começa depois do fechamento da Revisão 1 (etapa 6 concluída e o teste do usuário registrado em `docs/progresso-r1.md`).

## 1. Objetivo

Trazer o resto do EnforceDoze e deixar a mudança fácil. Em ordem de prioridade:

1. Economizar mais com a tela apagada, desligando rádios e sensores, e devolver tudo como estava.
2. Não atrapalhar: música, ligação, app em uso e roteador seguram ou mudam a sequência.
3. Escolher que apps escapam do Doze e ver quanto ele rendeu.
4. Importar a configuração do Hail e do EnforceDoze em um passo.
5. Acionar perfis por automações de fora, com permissão.

## 2. Decisões fechadas (não rediscutir sem o usuário pedir)

| Tema | Decisão |
|---|---|
| Revisão 1 | Todas as decisões dela continuam valendo, salvo esta tabela |
| Lista de desfazer | O que o app muda no sistema é gravado em disco **antes** de mudar, com o valor anterior. Ao acender a tela, ao reiniciar ou depois de uma queda, só isso é devolvido |
| O que já estava ligado ou desligado | Fica como estava. Economia de bateria ligada pelo usuário continua ligada |
| Rádios | Wi-Fi, dados móveis, Bluetooth e localização, cada um com a sua chave, todos desligados por padrão |
| Sensores | Chave única, com aviso de que afeta rotação, passos e o desbloqueio por rosto |
| Exceções | Ligação sempre segura a sequência. Música, app em uso, roteador e carregador são opções |
| Importação | Lê os arquivos de backup que os dois apps exportam. Mostra o que vai entrar antes de aplicar |
| API para automação | Intents documentadas, protegidas por uma permissão que o usuário concede a cada app. Desligada por padrão |
| Estatísticas | Só no aparelho, guardadas por 30 dias |
| Fora | Root, Dhizuku, gatilho por horário e Wi-Fi, gráficos avançados, sincronização entre aparelhos |

## 3. Ambiente

O mesmo da Revisão 1. Os arquivos de backup de exemplo do Hail e do EnforceDoze são gerados no CI, com os apps instalados nos emuladores.

## 4. Regras novas

1. **Gravar, mudar, conferir.** Cada mudança no sistema grava o valor anterior, aplica e lê de volta. Falhou a leitura: a mudança é desfeita e aparece no histórico.
2. **Devolver na ordem inversa.** O que foi desligado por último volta primeiro.
3. **Quem segura a sequência não a cancela.** Ao fim da ligação ou da música, com a tela ainda apagada, ela continua.
4. **Importar não congela.** A importação cria perfis e opções; congelar continua sendo escolha do usuário.

## 5. Metas verificáveis

| Meta | Como se mede |
|---|---|
| Rádios de volta em até 3 s depois de acender a tela | teste `RadioRestoreTest` |
| Nenhuma mudança perdida em 100 quedas forçadas no meio da sequência | `nightly.yml`, grupo de queda |
| Importar um backup com 200 apps em até 2 s | teste `ImportTest` |
| APK de release com até 5 MB | job `build` do `ci.yml` |

## 5a. Riscos e o que provar primeiro

| Risco | Prova barata e automática | Etapa que prova |
|---|---|---|
| O usuário `shell` não pode desligar dados, localização ou sensores em alguma versão | Uma chamada de cada por versão, lendo o valor depois | Etapa 1 |
| O app morre entre desligar e gravar, e o rádio fica desligado | Encerrar o processo em cada ponto da sequência e conferir a volta | Etapa 1 |
| Não dá para saber com segurança se há música ou ligação | Tocar áudio e simular ligação no emulador, lendo o estado pelo `UserService` | Etapa 2 |
| Restringir notificações depende de permissão que o `shell` não tem | Uma chamada por versão | Etapa 3 |
| O formato do backup muda entre versões dos dois apps | Ler backups gerados pelas 3 últimas versões de cada um | Etapa 4 |

## 6. Etapas

Cada etapa é uma sessão nova do agente, iniciada com a mensagem `iniciar etapa N da revisão 2`. Antes de começar, a sessão confere o "Pronto quando" da etapa anterior (o `AGENTS.md` explica como).

- **[CI]**: conferido no CI do GitHub, com o link da execução.
- **[USUÁRIO]**: o que só o usuário confere, no fechamento.

---

### Etapa 1: rádios, sensores e economia de bateria

**Objetivo:** escolher o que desligar com a tela apagada e encontrar tudo como estava ao acender.

**Provas dos riscos (primeiro)**

- Tabela do que o `shell` consegue mudar em cada versão, de 31 a 37. O que não der em uma versão some da tela nela.

**O que fazer**

1. `:core`: `UndoLog`, com gravação antes da mudança e devolução em ordem inversa.
2. `UserService`: ler e mudar cada rádio, sensores, biometria e economia de bateria.
3. Sequência da tela apagada passa a incluir esses passos, depois de congelar e antes do Doze.
4. Tela de opções, com uma frase sobre o efeito de cada chave.

**Pronto quando**

- [ ] [CI] cada chave desliga e volta, de API 31 a 37, onde a versão permite
- [ ] [CI] o que já estava desligado continua desligado depois de acender a tela
- [ ] [CI] encerrar o app em qualquer ponto não deixa nada desligado depois que ele volta
- [ ] [CI] reiniciar o emulador no meio devolve tudo

---

### Etapa 2: exceções

**Objetivo:** ouvir música, atender uma ligação ou usar o celular como roteador sem a sequência atrapalhar.

**Provas dos riscos (primeiro)**

- Ler áudio ativo, estado da ligação e roteador ligado pelo `UserService`, em todas as versões.

**O que fazer**

1. `:core`: regras de exceção como funções puras: o que segura, o que muda e o que continua depois.
2. Observadores no serviço, sem ficar perguntando ao sistema de tempo em tempo.
3. Tela de exceções, com ligação sempre ativa e as outras opcionais.
4. O histórico diz qual exceção agiu.

**Pronto quando**

- [ ] [CI] com áudio tocando, o app de música não congela e a rede continua
- [ ] [CI] uma ligação simulada segura a sequência, e ela continua ao desligar
- [ ] [CI] com o roteador ligado, dados e Wi-Fi não são desligados
- [ ] [CI] cada exceção aparece no histórico

---

### Etapa 3: lista de exceção do Doze, notificações e estatísticas

**Objetivo:** decidir quem escapa do Doze, silenciar apps durante ele e ver o resultado.

**Provas dos riscos (primeiro)**

- Mudar a lista de exceção e as notificações de um app de teste em cada versão, e desfazer.

**O que fazer**

1. Lista de exceção do Doze do sistema, com o que é do sistema marcado e protegido.
2. Notificações bloqueadas só durante o Doze, pela lista de desfazer.
3. Estatísticas: tempo em Doze, saídas de manutenção e bateria gasta com a tela apagada.
4. Exportar o histórico em texto, para anexar em um relato de problema.

**Pronto quando**

- [ ] [CI] a lista do app e a do sistema ficam iguais depois de cada mudança
- [ ] [CI] notificações voltam ao estado anterior ao acender a tela
- [ ] [CI] o tempo em Doze bate com o do sistema, com até 5% de diferença
- [ ] [CI] o histórico exportado não tem nada além de pacotes, horas e resultados

---

### Etapa 4: importar do Hail e do EnforceDoze

**Objetivo:** escolher o arquivo de backup, conferir e continuar de onde parou.

**Provas dos riscos (primeiro)**

- Gerar backups com as versões atuais dos dois apps no CI e guardá-los como fixtures.

**O que fazer**

1. `:core`: leitores dos dois formatos, tolerantes a campos desconhecidos.
2. Etiquetas do Hail viram perfis. Listas e opções do EnforceDoze viram opções do Frostnap.
3. Tela de conferência: o que entra, o que não tem equivalente, o que já não está instalado.
4. Aviso para desligar os dois apps antigos, com atalho para a tela de cada um.
5. Exportar e importar o próprio Frostnap.

**Pronto quando**

- [ ] [CI] backups reais dos dois apps importam sem perda do que tem equivalente
- [ ] [CI] arquivo quebrado ou de outro app mostra uma mensagem clara e não muda nada
- [ ] [CI] exportar e importar o Frostnap devolve a mesma configuração
- [ ] [CI] importar 200 apps leva até 2 s

---

### Etapa 5: automações de fora

**Objetivo:** acionar um perfil pelo Tasker, MacroDroid ou Automate.

**Provas dos riscos (primeiro)**

- Um app sem a permissão tenta acionar e não consegue, em todas as versões.

**O que fazer**

1. Ações para congelar, descongelar, abrir a janela de atualização e ler o estado de um perfil.
2. Permissão própria, com confirmação do usuário por app, e lista de quem tem acesso.
3. Só perfis podem ser acionados, pelo identificador. Nome de pacote não é aceito de fora.
4. `docs/automation.md` com exemplos.

**Pronto quando**

- [ ] [CI] app autorizado aciona o perfil e recebe o resultado
- [ ] [CI] app sem permissão é recusado e nada muda
- [ ] [CI] identificador inválido devolve erro e nada muda
- [ ] [CI] retirar o acesso vale na hora

---

### Etapa 6: fechamento e versão 0.2.0

**Objetivo:** aposentar o Hail e o EnforceDoze sem sentir falta de nada.

**Provas dos riscos (primeiro)**

- Atualizar da 0.1.0 para a 0.2.0 com perfis em uso, no ensaio do `release.yml`.

**O que fazer**

1. Revisar textos, telas e acessibilidade do que entrou.
2. Atualizar documentação, imagens e `CHANGELOG.md`.
3. Roteiro de teste para o usuário e correção do que ele achar.

**Pronto quando**

- [ ] [CI] `ci.yml` e `nightly.yml` verdes no commit da versão, com as metas da seção 5 registradas
- [ ] [USUÁRIO] importação feita com os backups reais dele
- [ ] [USUÁRIO] três dias de uso com rádios e exceções ligados
- [ ] [USUÁRIO] tag `v0.2.0` criada, e a atualização sobre a versão anterior mantém tudo

---

## 7. Para a Revisão 3 (só registro)

- Root e Dhizuku como outras formas de acesso.
- Primeiro uso guiado e revisão dos textos nos dois idiomas.
- F-Droid e IzzyOnDroid.
