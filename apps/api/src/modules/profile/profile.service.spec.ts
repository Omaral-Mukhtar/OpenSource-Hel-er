import { completenessOf } from './profile.service';

describe('profile completeness', () => {
  it('TC-03 requires an experience level and one language to be complete', () => {
    expect(
      completenessOf({
        experienceLevel: null,
        languages: ['TypeScript'],
        skills: [],
        description: null,
      }),
    ).toBe(30);
  });

  it('TC-03 scores level, languages, skills and description', () => {
    expect(
      completenessOf({
        experienceLevel: 'BEGINNER',
        languages: ['TypeScript', 'Python'],
        skills: ['React', 'Node.js', 'Docker'],
        description: 'Learning in public.',
      }),
    ).toBe(100);
  });
});
