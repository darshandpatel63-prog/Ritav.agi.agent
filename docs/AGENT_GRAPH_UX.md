# Agent Graph UX Specification

## Visual language

The board should use the interaction philosophy of Unreal Engine Blueprint/event graphs:
- dark grid canvas;
- clear node cards;
- typed ports;
- curved directional wires;
- details panel;
- minimap;
- graph search;
- direct manipulation.

It is an independent implementation, not copied Unreal code or branding.

## Node requirements

Every Agent Node shows:
- icon/name;
- role;
- status;
- task progress;
- waiting indicator;
- resource indicator;
- input ports;
- output ports.

Click -> open chat/details.

## Port requirements

Port types:
Task, Message, Data, File, Image, Audio, Video, Event, Approval, Status, Output.

Invalid type connections are rejected before persistence.

## Wire requirements

Wire stores stable node/port IDs. Node movement changes coordinates only.

Wire actions:
- create;
- reconnect;
- inspect;
- edit filters;
- edit allowed types;
- remove.

## Selection

Desktop:
- click;
- Ctrl/Cmd;
- marquee;
- drag group.

Mobile:
- tap;
- long press blank space;
- selection rectangle;
- move selection.

## Navigation

- pan;
- zoom;
- pinch;
- two-finger pan;
- minimap;
- fit;
- focus;
- search.

## Context menus

Agent:
Chat, Task, Connect, Duplicate, Copy to Project, Group, Permissions, Memory, Schedule, Pause/Resume, Delete, Export.

Canvas:
Add Agent, Group, Output, Connector, Paste, Auto-layout, Fit.

## Frames

Frames organize:
- teams;
- groups;
- workflows.

They are visual structures, not automatic security boundaries.

## Multi-select

A selection can be moved, copied, grouped, connected, assigned tasks or copied into a new project.

## Live tracking

Show:
- state;
- task;
- progress;
- permission wait;
- resource state;
- output.

Never show internal Jai Shree Ganesh.

## Accessibility

Provide non-drag alternatives where practical and never use color as the sole state indicator.

## Scale

Use virtualization/culling/batched updates for large graphs.
