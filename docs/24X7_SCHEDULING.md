# 24x7 Scheduling, Sleep and Resume

## Continuous work

Agents may work continuously where the OS permits background execution and device conditions are safe.

## Scheduling

Support:
- immediate;
- scheduled;
- recurring;
- time-limited;
- sleep-after-duration.

Maximum user-requested work window can be 24 hours. Twenty-four hours is not a target.

## Sleep

When timer ends:
1. stop scheduling new work;
2. finish safe atomic step where practical;
3. checkpoint;
4. write a useful normal status message;
5. sleep.

## Resume

1. health check;
2. permission check;
3. connector check;
4. app/process check;
5. checkpoint restore;
6. dependency check;
7. re-observe external state;
8. resume.

## Background truth

If OS suspends/kills the process, runtime must show suspended/stopped status instead of pretending that work continued.

## User interaction

When user starts actively using the device, interactive work gets priority.

## Waiting

Network/permission/device waits remain durable and are resumed when dependencies return.
