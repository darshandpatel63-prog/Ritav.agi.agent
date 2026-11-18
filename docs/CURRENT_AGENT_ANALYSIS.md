# Current Agent Landscape Analysis — 2026

This file uses current public documentation as design research. It does not claim parity, copying or superiority.

## OpenAI

Current OpenAI documentation describes agents that use tools, work with other agents, maintain context, support orchestration/handoffs, background/long-running execution, approvals/guardrails and computer-use workflows. The SDK documentation distinguishes handoffs from manager-controlled specialist-as-tool patterns.

Sources:
https://developers.openai.com/api/docs/guides/agents
https://developers.openai.com/api/docs/guides/agents/sdk
https://developers.openai.com/api/docs/guides/agents/orchestration
https://developers.openai.com/api/docs/guides/agents/running-agents
https://developers.openai.com/api/docs/guides/agents-api/computer-use
https://developers.openai.com/api/docs/guides/agents-api/multi-agent

Ritav adopts:
- multi-agent orchestration;
- explicit tools;
- stateful runs;
- approval points;
- computer-use;
- specialist handoffs.

## Anthropic

Anthropic has publicly documented computer use based on screen interpretation and cursor/keyboard interaction.

Source:
https://www.anthropic.com/news/3-5-models-and-computer-use

Ritav adopts the closed-loop principle:
Observe -> Action -> Observe -> Verify.

## Google

Google's Project Mariner research explored browser agents, multitasking and teach-and-repeat reusable workflows.

Sources:
https://blog.google/innovation-and-ai/models-and-research/google-deepmind/google-gemini-ai-update-december-2024/
https://blog.google/innovation-and-ai/technology/ai/io-2025-keynote/

Ritav adopts reusable procedural learning and browser orchestration, but keeps the user in control of the visual graph.

## Grok Bot

xAI announced Grok Bot on August 11, 2026 as always-on team agents with their own computer, app/tool use, memory, agent messaging and approval pauses. Current Grok Bot docs describe persistent computers, parallel agent coordination and workflow learning.

Sources:
https://x.ai/news/introducing-grok-bot
https://docs.x.ai/grok-bot/overview

Ritav adopts:
- persistent teammates;
- long-running work;
- agent-to-agent coordination;
- memory;
- computer/app operation;
- approval interruption.

Ritav differentiates through explicit user-owned graph topology, project isolation, detailed capability routing and local device governance.

## Manus

Manus documents persistent cloud computers and a local My Computer capability that can operate local files, applications and terminal tooling. It also documents long-running automation, local workflows and user takeover.

Sources:
https://help.manus.im/en/articles/15392111-what-is-the-cloud-computer
https://help.manus.im/en/articles/14178443-what-is-the-my-computer-feature-capable-of
https://help.manus.im/en/articles/14178443-what-is-the-my-computer-feature-capable-of
https://manus.im/download

Ritav adopts:
- local computer operation;
- persistent work;
- application/tool access;
- takeover/recovery concept;
- broad creation workflows.

Ritav's default architecture remains local-first instead of depending on a developer-owned persistent cloud computer.

## Devin

Devin publicly documents engineering execution, browser/desktop visual QA, fleets of agents, scheduled work, local/cloud tooling, code migration and documentation.

Sources:
https://devin.ai/
https://devin.ai/desktop
https://devin.ai/cli

Ritav adopts:
- software-engineering loops;
- visual QA;
- parallel agents;
- scheduling;
- local tooling;
- reusable extensions/skills.

## Feature synthesis

Useful common patterns:
- persistent agent identity;
- multi-agent delegation;
- tool/capability access;
- computer-use;
- browser work;
- scheduled work;
- memory;
- reusable skills;
- human approval;
- long-running tasks;
- visual verification.

Ritav adds/locks:
- Blueprint-style agent graph;
- user-defined hierarchy;
- multiple CEO agents;
- project isolation;
- explicit cross-project bridges;
- output routing nodes;
- per-website permission graph;
- local model sharing with Ritav ecosystem;
- device thermal governor;
- workflow-only production release;
- continuous verified learning without routine base-model replacement.


## Important synthesis rule

The examples above are capability references, not a whitelist. Ritav should continue researching other significant agent products and frameworks. New findings must enter a provider-neutral capability registry and be evaluated on user value, correctness, safety, privacy, offline feasibility, device cost, interoperability and testability.

A provider feature is adopted as a Ritav capability only after it is translated into a generic product requirement. For example, "computer control" becomes a generic computer-use capability; it does not become "Unreal control" or "Grok control." Likewise, "software installation" becomes target-aware installation, not a permanent Unreal-specific workflow.
