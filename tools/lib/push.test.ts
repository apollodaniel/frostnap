import { describe, expect, test } from 'bun:test';
import { protectedRefs } from './push';

describe('protectedRefs', () => {
  test('main is refused, however it is pushed', () => {
    expect(protectedRefs('refs/heads/main a refs/heads/main b\n')).toHaveLength(1);
    expect(protectedRefs('HEAD a refs/heads/main b\n')).toHaveLength(1);
    expect(protectedRefs('(delete) 0 refs/heads/main b\n')).toHaveLength(1);
  });
  test('other branches and tags go through', () => {
    expect(protectedRefs('refs/heads/fix/main a refs/heads/fix/main b\nrefs/tags/v0.1.0 a refs/tags/v0.1.0 0\n')).toEqual([]);
    expect(protectedRefs('')).toEqual([]);
  });
});
