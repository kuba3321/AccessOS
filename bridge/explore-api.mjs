// Previous QA approval was limited to a completed image experiment.
// Do not read credentials, collect images or fall back to another provider.
export function createCloudPlanner() {
  return async () => 'abort'
}
