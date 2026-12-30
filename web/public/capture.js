// AudioWorklet: passa i campioni alla pagina così come arrivano. L'uscita resta muta.
const SIZE = 2048;

class Capture extends AudioWorkletProcessor {
  constructor() {
    super();
    this.block = new Float32Array(SIZE);
    this.filled = 0;
  }

  process(inputs) {
    const input = inputs[0]?.[0];
    if (!input) return true;
    let from = 0;
    while (from < input.length) {
      const count = Math.min(input.length - from, SIZE - this.filled);
      this.block.set(input.subarray(from, from + count), this.filled);
      this.filled += count;
      from += count;
      if (this.filled === SIZE) {
        this.port.postMessage(this.block, [this.block.buffer]);
        this.block = new Float32Array(SIZE);
        this.filled = 0;
      }
    }
    return true;
  }
}

registerProcessor('capture', Capture);
